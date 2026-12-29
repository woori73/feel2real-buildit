package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 지수선물 하루치 시세 CSV의 DB 보관본(futures_daily_data). 서버 파일이 사라지면 여기서 되살린다. */
@Component
class FuturesArchive {
    private final JdbcTemplate db;
    FuturesArchive(JdbcTemplate db){this.db=db;}

    /** 더 많이 받은 쪽만 남긴다. */
    void save(LocalDate day,String kind,String contract,List<String> lines) {
        int count=lines.size()-1;
        if(count<=rows(day,kind))return;
        db.update("""
            INSERT INTO futures_daily_data(trade_date,kind,contract,row_count,csv,saved_at) VALUES (?,?,?,?,?,CURRENT_TIMESTAMP(6))
            ON DUPLICATE KEY UPDATE contract=VALUES(contract),row_count=VALUES(row_count),csv=VALUES(csv),saved_at=VALUES(saved_at)
            """,day,kind,contract,count,String.join("\n",lines)+"\n");
    }
    int rows(LocalDate day,String kind) {
        return db.queryForList("SELECT row_count FROM futures_daily_data WHERE trade_date=? AND kind=?",Integer.class,day,kind)
            .stream().findFirst().orElse(0);
    }
    String read(LocalDate day,String kind) {
        return db.queryForObject("SELECT csv FROM futures_daily_data WHERE trade_date=? AND kind=?",String.class,day,kind);
    }
}
