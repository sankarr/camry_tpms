package app.camry.tirecheck;
import java.util.*;
import java.io.IOException;

abstract class Reader {
 abstract String query(String command) throws Exception;
 abstract void status(String s);
 abstract void display();
 String pressure,temperature;
 String[] ids=new String[4];
 int attempts;
 void setup(String... commands)throws Exception {
  for(String cmd:commands) if(!query(cmd).matches("(?s)(.*\\s)?OK")) throw new IOException("Adapter rejected "+cmd);
 }
 String[] frames(String cmd)throws Exception{
  String reply=query(cmd);
  if(reply.matches("(?s).*(ERROR|UNABLE|STOPPED|[?]).*"))throw new IOException(cmd+" returned "+reply);
  return reply.replaceAll("[ \\t]","").split("[\\r\\n]+");
 }
 String block(String code)throws Exception{
  String partial=null;
  for(int i=1;i<=attempts;i++){
   status((code.equals("30")?"Pressure":"Temperature")+"  ·  Attempt "+i+" of "+attempts);
   String first=null;
   for(String cmd:new String[]{"2A0221"+code+"00000000","2A30000000000000","2A30000000000000"}){
    for(String line:frames(cmd)){
     if(line.matches("7582A100761"+code+"[A-F0-9]{6}"))partial=first=line.substring(13);
     else if(first!=null && line.matches("7582A21[A-F0-9]{4}([A-F0-9]{2}){0,4}"))return first+line.substring(7,11);
     else if(line.startsWith("7582A10"))first=null;
    }
   }
  }
  return partial;
 }
 static String sample(String data,int i,boolean psi){
  if(data==null||data.length()<2*i+2)return "—";
  int n=Integer.parseInt(data.substring(i*2,i*2+2),16);
  if(n==0||n==255)return "N/A";
  return String.format(Locale.US,psi?"%.1f psi":"%.1f °F",psi?(n/58.0-0.5)*14.50377:(n-40)*1.8+32);
 }
 String read(int count)throws Exception{
  attempts=count;
  status("Checking CAN and receive filter…");
  setup("ATTP6","ATH1","ATS1");
  String engine="7E8064100";
  if(!query("0100").replaceAll("\\s","").contains(engine))throw new IOException("No engine response. Check ignition and adapter.");
  setup("ATAL","ATCAF0","ATCFC0","ATSH7E0","ATCRA758");
  String blocked=query("0201000000000000");
  setup("ATCRA7E8");
  if(!blocked.contains("NO DATA")||!query("0201000000000000").replaceAll("\\s","").contains(engine))throw new IOException("Raw CAN or receive filter test failed.");
  setup("ATSH750","ATCRA758","ATAT0","ATST32");
  pressure=block("30");display();
  Thread.sleep(800);
  temperature=block("16");display();
  for(int round=1;round<=count && Arrays.asList(ids).contains(null);round++){
   status("Sensor IDs  ·  Attempt "+round+" of "+count);
   for(int i=0;i<4;i++)if(ids[i]==null){
    for(String line:frames(String.format(Locale.US,"2A0221%02X00000000",15+i))){
     if(line.matches("7582A0661(0F|10|11|12)[0-9A-F]{8}")){
      ids[Integer.parseInt(line.substring(9,11),16)-15]=line.substring(12);
      display();
     }
    }
   }
  }
  if(pressure==null||temperature==null||pressure.length()<10||temperature.length()<10||Arrays.asList(ids).contains(null))return "Incomplete replies. Check connection and retry.";
  return "Read complete";
 }
}
