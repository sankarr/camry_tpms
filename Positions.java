package app.camry.tirecheck;
import java.util.Arrays;

final class Positions {
 static final String[] names={"Front left","Front right","Rear left","Rear right"};
 final String[] sensors=new String[4];
 int find(String id){
  return id==null?-1:Arrays.asList(sensors).indexOf(id);
 }
 String label(String id){
  int i=find(id);
  return i<0?"Set":names[i];
 }
 void assign(String id,int target){
  if(id==null||!id.matches("[0-9A-F]{7}")||id.equals("0000000")||id.equals("FFFFFFF"))throw new IllegalArgumentException();
  int old=find(id);
  if(old>=0)sensors[old]=target<0?null:sensors[target];
  if(target>=0)sensors[target]=id;
 }
}
