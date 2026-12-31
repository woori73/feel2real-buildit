package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.jdbc.core.JdbcTemplate;

/** 값은 시험용으로 지은 것이다. 칸 순서는 KIS 공식 예제의 지수선물 실시간체결가와 같다. */
class FuturesTicksTest {
    private static final LocalDateTime NOW=LocalDateTime.of(2027,1,11,8,45,1,250_000_000);
    private final KospiFuturesCollector market=mock(KospiFuturesCollector.class);
    private final JdbcTemplate db=mock(JdbcTemplate.class);
    private final FuturesTicks ticks=new FuturesTicks(market,db);

    @BeforeEach
    void open() {
        when(market.active()).thenReturn(true);
        when(market.code(any(LocalDate.class))).thenReturn("A01703");
    }
    private static String one(String code,String time,String price,String qty,String total) {
        String[] f=new String[FuturesTicks.FIELDS];
        Arrays.fill(f,"0");
        f[0]=code;f[1]=time;f[5]=price;f[9]=qty;f[10]=total;f[34]="500.10";f[35]="500.05";f[36]="7";f[37]="9";
        return String.join("^",f);
    }
    private List<Object[]> writes() {
        return mockingDetails(db).getInvocations().stream().filter(x->x.getMethod().getName().equals("update")).map(x->x.getArguments()).toList();
    }
    private static String csv(Object[] row) throws Exception {
        return new String(new GZIPInputStream(new ByteArrayInputStream((byte[])row[row.length-1])).readAllBytes(),StandardCharsets.UTF_8);
    }

    @Test
    void 이어_붙은_체결을_모두_나눠_한_번에_저장한다() throws Exception {
        // given 두 건이 한 묶음으로, 한 건이 따로 온다
        ticks.accept(2,one("A01703","084500","500.10","3","3")+"^"+one("A01703","084501","500.05","2","5"),NOW);
        ticks.accept(1,one("A01703","084501","499.95","4","9"),NOW);
        // when
        ticks.save();
        ticks.save();
        // then 저장은 한 번이고 순서와 계약 수가 맞다
        assertThat(writes()).hasSize(1);
        assertThat(writes().getFirst()).contains(NOW.toLocalDate(),"A01703",3,9);
        assertThat(csv(writes().getFirst())).isEqualTo("""
            2027-01-11,084500,08:45:01.250,500.10,3,500.05,500.10,9,7,3
            2027-01-11,084501,08:45:01.250,500.05,2,500.05,500.10,9,7,5
            2027-01-11,084501,08:45:01.250,499.95,4,500.05,500.10,9,7,9
            """);
    }

    @Test
    void 다른_월물과_깨진_줄은_적지_않는다() {
        // given
        ticks.accept(1,one("A01706","084500","500.10","3","3"),NOW);
        ticks.accept(1,one("A01703","084500","=1+1","3","3"),NOW);
        ticks.accept(1,one("A01703","996100","500.10","3","3"),NOW);
        ticks.accept(1,"A01703^084500",NOW);
        // when
        ticks.save();
        // then
        assertThat(writes()).isEmpty();
    }

    @Test
    void 저장에_실패하면_다음_분에_함께_저장한다() throws Exception {
        // given 첫 저장이 실패한다
        doThrow(new TransientDataAccessResourceException("x")).when(db).update(anyString(),any(Object[].class));
        ticks.accept(1,one("A01703","084500","500.10","3","3"),NOW);
        ticks.save();
        reset(db);
        ticks.accept(1,one("A01703","084501","500.05","2","5"),NOW);
        // when
        ticks.save();
        // then 먼저 온 것이 앞에 있다
        assertThat(csv(writes().getFirst()).lines().map(x->x.split(",")[1])).containsExactly("084500","084501");
    }

    @Test
    void 실시간_연결로_온_선물_체결이_기록으로_간다() {
        // given
        var socket=new WemadeKisWebSocket(mock(WemadeKisClient.class),new ObjectMapper(),ticks,System::currentTimeMillis);
        when(market.code(any(LocalDate.class))).thenReturn("A01703");
        // when 암호화된 묶음은 빼고 받는다
        socket.handleMessage("0|H0IFCNT0|002|"+one("A01703","100000","500.10","3","3")+"^"+one("A01703","100000","500.10","1","4"));
        socket.handleMessage("1|H0IFCNT0|001|"+one("A01703","100000","500.10","3","7"));
        ticks.save();
        // then
        assertThat(writes()).hasSize(1);
        assertThat(writes().getFirst()).contains(2,4);
    }

    @Test
    void 하루치를_머리글과_함께_잇는다() throws Exception {
        // given
        when(db.queryForList(anyString(),eq(byte[].class),any(Object[].class))).thenReturn(List.of(gz("a\n"),gz("b\n")));
        var out=new java.io.ByteArrayOutputStream();
        // when
        ticks.export(NOW.toLocalDate(),java.time.LocalTime.MIN,java.time.LocalTime.MAX,out);
        // then
        assertThat(out.toString(StandardCharsets.UTF_8)).isEqualTo(FuturesTicks.HEADER+"a\nb\n");
    }
    private static byte[] gz(String s) throws Exception {
        var b=new java.io.ByteArrayOutputStream();
        try(var g=new java.util.zip.GZIPOutputStream(b)){g.write(s.getBytes(StandardCharsets.UTF_8));}
        return b.toByteArray();
    }
}
