import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.regex.*;

public class Main {
  static final String TOKEN = System.getenv("DEVICE_TOKEN");
  static final String DB_PATH = System.getenv().getOrDefault("DB_PATH", "data/drainsense.db");
  static Connection db;
  static void initDb() throws Exception {
    Path p=Path.of(DB_PATH); if(p.getParent()!=null) Files.createDirectories(p.getParent());
    db=DriverManager.getConnection("jdbc:sqlite:"+p.toAbsolutePath());
    try(Statement s=db.createStatement()) {
      s.executeUpdate("PRAGMA journal_mode=WAL");
      s.executeUpdate("CREATE TABLE IF NOT EXISTS readings(id INTEGER PRIMARY KEY AUTOINCREMENT, recorded_at INTEGER NOT NULL, methane INTEGER NOT NULL, air_quality INTEGER NOT NULL, warming_up INTEGER NOT NULL, station TEXT NOT NULL)");
      s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_readings_time ON readings(recorded_at DESC)");
    }
  }
  static synchronized void insert(long ts,int m,int a,boolean warm,String station)throws SQLException{
    try(PreparedStatement p=db.prepareStatement("INSERT INTO readings(recorded_at,methane,air_quality,warming_up,station) VALUES(?,?,?,?,?)")){
      p.setLong(1,ts);p.setInt(2,m);p.setInt(3,a);p.setInt(4,warm?1:0);p.setString(5,station);p.executeUpdate();
    }
  }
  static String readBody(HttpExchange x)throws IOException{return new String(x.getRequestBody().readNBytes(4097),StandardCharsets.UTF_8);}
  static int num(String j,String k){Matcher m=Pattern.compile("\\\""+k+"\\\"\\s*:\\s*(\\d+)").matcher(j);if(!m.find())throw new IllegalArgumentException("missing "+k);int n=Integer.parseInt(m.group(1));if(n<0||n>4095)throw new IllegalArgumentException("range");return n;}
  static boolean bool(String j,String k){Matcher m=Pattern.compile("\\\""+k+"\\\"\\s*:\\s*(true|false)",Pattern.CASE_INSENSITIVE).matcher(j);return m.find()&&Boolean.parseBoolean(m.group(1));}
  static String str(String j,String k,String def){Matcher m=Pattern.compile("\\\""+k+"\\\"\\s*:\\s*\\\"([^\\\"]*)\\\"").matcher(j);return m.find()?m.group(1):def;}
  static void send(HttpExchange x,int code,String body,String type)throws IOException{
    x.getResponseHeaders().set("Content-Type",type+"; charset=utf-8");x.getResponseHeaders().set("Cache-Control","no-store");x.getResponseHeaders().set("Access-Control-Allow-Origin","*");x.getResponseHeaders().set("Access-Control-Allow-Headers","Content-Type, Authorization");x.getResponseHeaders().set("Access-Control-Allow-Methods","GET, POST, OPTIONS");byte[] b=body.getBytes(StandardCharsets.UTF_8);x.sendResponseHeaders(code,b.length);try(OutputStream o=x.getResponseBody()){o.write(b);}x.close();
  }
  static String row(ResultSet r)throws SQLException{return "{\"id\":"+r.getLong("id")+",\"timestamp\":"+r.getLong("recorded_at")+",\"methane\":"+r.getInt("methane")+",\"airQuality\":"+r.getInt("air_quality")+",\"warmingUp\":"+(r.getInt("warming_up")==1)+",\"station\":\""+r.getString("station").replace("\"","'")+"\"}";}
  static synchronized String latest()throws SQLException{
    try(Statement s=db.createStatement();ResultSet r=s.executeQuery("SELECT * FROM readings ORDER BY id DESC LIMIT 1")){
      if(!r.next())return "{\"live\":false,\"message\":\"No readings stored yet\"}";
      long age=System.currentTimeMillis()-r.getLong("recorded_at");return "{\"live\":"+(age<15000)+",\"ageMs\":"+age+",\"reading\":"+row(r)+"}";
    }
  }
  static synchronized String history(int limit)throws SQLException{
    StringBuilder b=new StringBuilder("[" );try(PreparedStatement p=db.prepareStatement("SELECT * FROM readings ORDER BY id DESC LIMIT ?")){p.setInt(1,Math.max(1,Math.min(500,limit)));try(ResultSet r=p.executeQuery()){boolean first=true;while(r.next()){if(!first)b.append(',');first=false;b.append(row(r));}}}return b.append(']').toString();
  }
  static synchronized String summary()throws SQLException{
    try(Statement s=db.createStatement();ResultSet r=s.executeQuery("SELECT COUNT(*) n, MAX(recorded_at) last, AVG(methane) mm, AVG(air_quality) aa FROM readings")){r.next();return "{\"totalRecords\":"+r.getLong("n")+",\"lastTimestamp\":"+r.getLong("last")+",\"avgMethane\":"+r.getDouble("mm")+",\"avgAirQuality\":"+r.getDouble("aa")+"}";}
  }
  public static void main(String[] args)throws Exception{
    initDb();int port=Integer.parseInt(System.getenv().getOrDefault("PORT","8081"));HttpServer server=HttpServer.create(new InetSocketAddress("0.0.0.0",port),0);
    server.createContext("/health",x->send(x,200,"OK","text/plain"));
    server.createContext("/api/data",x->{try{
      if(x.getRequestMethod().equals("OPTIONS")){send(x,204,"","text/plain");return;}
      if(x.getRequestMethod().equals("POST")){
        String auth=x.getRequestHeaders().getFirst("Authorization");if(TOKEN==null||TOKEN.isBlank()||auth==null||!auth.equals("Bearer "+TOKEN)){send(x,401,"{\"error\":\"unauthorized\"}","application/json");return;}
        String j=readBody(x);if(j.length()>4096)throw new IllegalArgumentException();int m=num(j,"methane"),a=num(j,"airQuality");boolean w=bool(j,"warmingUp");String station=str(j,"station","Drainage Monitoring Station 01");insert(System.currentTimeMillis(),m,a,w,station);send(x,200,"{\"ok\":true}","application/json");
      }else if(x.getRequestMethod().equals("GET"))send(x,200,latest(),"application/json");else send(x,405,"{}","application/json");
    }catch(Exception e){send(x,400,"{\"error\":\"invalid request\"}","application/json");}});
    server.createContext("/api/history",x->{try{send(x,200,history(200),"application/json");}catch(Exception e){send(x,500,"[]","application/json");}});
    server.createContext("/api/summary",x->{try{send(x,200,summary(),"application/json");}catch(Exception e){send(x,500,"{}","application/json");}});
    server.createContext("/api/export.csv",x->{try{StringBuilder b=new StringBuilder("id,timestamp,methane_raw_adc,mq135_raw_adc,warming_up,station\n");try(Statement s=db.createStatement();ResultSet r=s.executeQuery("SELECT * FROM readings ORDER BY id")){while(r.next())b.append(r.getLong("id")).append(',').append(Instant.ofEpochMilli(r.getLong("recorded_at"))).append(',').append(r.getInt("methane")).append(',').append(r.getInt("air_quality")).append(',').append(r.getInt("warming_up")).append(',').append('"').append(r.getString("station").replace("\"","\"\"")).append('"').append('\n');}x.getResponseHeaders().set("Content-Disposition","attachment; filename=drainsense-history.csv");send(x,200,b.toString(),"text/csv");}catch(Exception e){send(x,500,"export failed","text/plain");}});
    server.createContext("/",x->{try{send(x,200,Files.readString(Path.of("docs/index.html")),"text/html");}catch(Exception e){send(x,500,"Dashboard file not found","text/plain");}});
    server.start();System.out.println("DrainSense API listening on "+port+"; SQLite: "+DB_PATH);
  }
}
