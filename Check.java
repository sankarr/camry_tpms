package app.camry.tirecheck;
public class Check extends Reader{
 int raw,fc;
 void status(String s){}
 void display(){}
 String query(String cmd){
  if(cmd.equals("0100"))return "7E8 06 41 00";
  if(cmd.startsWith("0201"))return raw++==0?"NO DATA":"7E8 06 41 00";
  if(cmd.startsWith("AT"))return "OK";
  if(cmd.startsWith("2A30"))return ++fc%2==0?"758 2A 21 41 00 00 00 00 00":"NO DATA";
  String code=cmd.substring(6,8);
  if(code.equals("30"))return "758 2A 10 07 61 30 A9 00 FF";
  if(code.equals("16"))return "7582A100761163C4040";
  return "7582A0661"+code+"F12345"+code;
 }
 public static void main(String[] args)throws Exception{
  Check c=new Check();
  assert c.read(1).equals("Read complete");
  assert c.pressure.equals("A900FF4100");
  assert sample(c.pressure,0,true).equals("35.0 psi");
  assert sample(c.temperature,0,false).equals("68.0 °F");
  assert sample(c.pressure,2,true).equals("N/A");
  assert c.ids[0].equals("123450F")&&c.ids[3].equals("1234512");
  c.fc=1;c.attempts=1;
  Check partial=new Check(){String query(String cmd){return cmd.startsWith("2A30")?"NO DATA":super.query(cmd);}};
  partial.attempts=1;assert sample(partial.block("30"),3,true).equals("—");
  Positions p=new Positions(); String a="0123456",b="A123456";
  p.assign(a,0);p.assign(b,3);
  Positions restored=new Positions();System.arraycopy(p.sensors,0,restored.sensors,0,4);
  assert restored.label(b).equals("Rear right")&&restored.label(a).equals("Front left");
  restored.assign(a,3);assert restored.find(b)==0&&restored.find(a)==3;
  restored.assign("AAA0001",3);assert restored.find(a)==-1;
  restored.assign(b,-1);assert restored.find(b)==-1&&restored.find(null)==-1;
  System.out.println("Tests passed");
 }
}
