import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;

// One-time reconciliation for the private rehearsal database only.
class RoomFlyway {
  static final String TABLE = "flyway_schema_history";
  static final String BACKUP = "codi_rehearsal_1490_history_backup";
  static final String PAIR = "version in ('1170','1171','1179','1180')";
  static Flyway flyway(String location) {
    return Flyway.configure().dataSource(System.getenv("PILOT_JDBC"),"codi_staging",System.getenv("PILOT_DB_SECRET"))
        .locations("filesystem:"+location).load();
  }
  static int count(Statement s, String sql) throws SQLException {
    try(ResultSet r=s.executeQuery(sql)){r.next();return r.getInt(1);}
  }
  public static void main(String[] args) throws Exception {
    try(Connection c=DriverManager.getConnection(System.getenv("PILOT_JDBC"),"codi_staging",System.getenv("PILOT_DB_SECRET"));
        Statement s=c.createStatement()) {
      try(ResultSet r=s.executeQuery("SELECT DATABASE(),CURRENT_USER()")){
        r.next();
        if(!"feel2real_codi_staging".equals(r.getString(1)) || !"codi_staging@10.0.1.39".equals(r.getString(2)))
          throw new IllegalStateException("Not the measured pilot account/database");
      }
      if(count(s,"SELECT GET_LOCK('codi_stage_1490_repair',10)")!=1) throw new IllegalStateException("Busy");
      if(args[0].equals("rollback")){
        if (count(s,"SELECT COUNT(*) FROM "+BACKUP+" WHERE version in ('1170','1171') AND success=1 AND type='SQL'")!=2)
          throw new IllegalStateException("Original pair missing from staging backup");
        c.setAutoCommit(false);
        s.executeUpdate("DELETE FROM "+TABLE+" WHERE "+PAIR);
        s.executeUpdate("INSERT INTO "+TABLE+" SELECT * FROM "+BACKUP+" WHERE "+PAIR);
        c.commit();
        System.out.println("Restored original two staging version entries. Application data retained.");
        return;
      }
      if(count(s,"SELECT COUNT(*) FROM "+TABLE+" WHERE version in ('1179','1180') AND success=1 AND type='SQL'")==2){
        flyway(args[2]).validate();
        System.out.println("Canonical staging migrations already validated.");
        return;
      }
      if(count(s,"SELECT COUNT(*) FROM "+TABLE+" WHERE "+PAIR)!=2 ||
         count(s,"SELECT COUNT(*) FROM "+TABLE+" WHERE version in ('1170','1171') AND type='SQL' AND success=1")!=2 ||
         count(s,"SELECT COUNT(*) FROM "+TABLE+" WHERE success=0 OR (version IS NOT NULL AND CAST(version AS UNSIGNED)>1172)")!=0)
        throw new IllegalStateException("Unexpected staging history; stopping");
      s.execute("CREATE TABLE IF NOT EXISTS "+BACKUP+" LIKE "+TABLE);
      if(count(s,"SELECT COUNT(*) FROM "+BACKUP)==0)
        s.executeUpdate("INSERT INTO "+BACKUP+" SELECT * FROM "+TABLE);
      if(count(s,"SELECT COUNT(*) FROM "+BACKUP+" b JOIN "+TABLE+" h ON h.installed_rank=b.installed_rank AND h.version=b.version AND h.checksum=b.checksum WHERE b.version IN ('1170','1171') AND b.success=1")!=2)
        throw new IllegalStateException("Existing pilot backup does not match");
      // The bridge contains the original applied SQL and no-op markers for the identical renamed files.
      // Validating the original checksums on migrate prevents accepting a different previous schema.
      Files.createFile(Path.of(args[3]));
      flyway(args[1]).migrate();
      var canonical=flyway(args[2]);
      canonical.repair();
      canonical.validate();
      if(count(s,"SELECT COUNT(*) FROM "+TABLE+" WHERE type='SQL' AND success=1 AND version IN ('1172','1179','1180')")!=3)
        throw new IllegalStateException("Final versions missing");
      System.out.println("Staging Flyway repair and validate succeeded: V1172 V1179 V1180. Original data preserved.");
    }
  }
}
