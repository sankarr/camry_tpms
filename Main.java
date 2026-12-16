package app.camry.tirecheck;
import android.app.*;
import android.os.*;
import android.bluetooth.*;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import android.content.pm.PackageManager;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class Main extends Activity {
 final int bg=0xff0c1823,panel=0xff182c3b,mint=0xff65e7c3,white=0xfff6fafc,gray=0xffbacddd;
 LinearLayout body;
 TextView status,log,adapter,attempt;
 TextView[] cells=new TextView[12];
 Button start,select;
 final int PICK=1,READ=2;
 android.content.SharedPreferences connection;
 void updateAdapter(){
  boolean saved=connection.contains("address");
  adapter.setText(connection.getString("label","Pair your ELM327 in Bluetooth settings first."));
  start.setEnabled(saved);
  start.setAlpha(saved?1f:0.45f);
 }
 void clearReadings(){
  log.setText("");
  for(TextView cell:cells)cell.setText("—");
  refreshWheels();
 }
 SeekBar slider;
 volatile Session active;
 String permission="android.permission.BLUETOOTH_CONNECT";
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 GradientDrawable box(int color){
  GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(14));return d;
 }
 TextView label(LinearLayout parent,String s,int size,int color){
  TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
  v.setPadding(0,dp(6),0,dp(6));parent.addView(v);return v;
 }
 final Positions positions=new Positions();
 final TextView[] wheels=new TextView[4];
 android.content.SharedPreferences prefs;
 void refreshWheels(){
  for(int i=0;i<4;i++){
   String id=cells[i*3].getText().toString();
   boolean valid=id.matches("[0-9A-F]{7}")&&!id.equals("0000000")&&!id.equals("FFFFFFF");
   for(int j=0;j<4;j++)if(i!=j&&id.contentEquals(cells[j*3].getText()))valid=false;
   wheels[i].setText(valid?positions.label(id):"—");
   wheels[i].setTextColor(valid?mint:gray);
   LinearLayout row=(LinearLayout)wheels[i].getParent();
   row.setEnabled(valid);
   row.setOnClickListener(v->pick(id));
  }
 }
 void saveWheel(String id,int target){
  positions.assign(id,target);
  android.content.SharedPreferences.Editor edit=prefs.edit();
  for(int i=0;i<4;i++)edit.putString("wheel"+i,positions.sensors[i]);
  edit.apply();
  refreshWheels();
  Toast.makeText(this,"Positions saved",Toast.LENGTH_SHORT).show();
 }
 void pick(String id){
  int old=positions.find(id);
  String[] choices=new String[5];
  for(int i=0;i<4;i++)choices[i]=Positions.names[i]+(positions.sensors[i]==null?"":"  ·  "+positions.sensors[i]);
  choices[4]="Unassigned";
  new AlertDialog.Builder(this).setTitle("Sensor "+id)
   .setSingleChoiceItems(choices,old<0?4:old,(dialog,n)->{
    dialog.dismiss();
    if(n==4){saveWheel(id,-1);return;}
    if(old==n)return;
    String other=positions.sensors[n];
    if(other==null){saveWheel(id,n);return;}
    String message=old<0?"Replace "+other+" with "+id+" at "+Positions.names[n]+"?":
     "Move "+id+" to "+Positions.names[n]+" and "+other+" to "+Positions.names[old]+"?";
    new AlertDialog.Builder(this).setMessage(message).setNegativeButton("Cancel",null)
     .setPositiveButton(old<0?"Replace":"Swap",(d,w)->saveWheel(id,n)).show();
   }).setNegativeButton("Cancel",null).show();
 }
 void row(int i){
  LinearLayout r=new LinearLayout(this);
  r.setPadding(dp(8),dp(9),dp(8),dp(9));
  if(i>=0)r.setBackground(box(panel));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(5);body.addView(r,lp);
  String[] titles={"Tire","Sensor ID","Pressure","Temp"};
  for(int j=0;j<4;j++){
   TextView v=label(r,i<0?titles[j]:j==0?""+(i+1):"—",i<0?12:14,i<0?gray:j==2?mint:white);
   v.setGravity(17);
   v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,j==0?0.95f:1f));
   if(i>=0&&j==0)wheels[i]=v;
   if(i>=0&&j>0)cells[i*3+j-1]=v;
  }
 }
 public void onCreate(Bundle state){
  super.onCreate(state);
  getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(bg);
  body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(18),dp(22),dp(18),dp(30));scroll.addView(body);setContentView(scroll);
  label(body,"CAMRY    /    TPMS",13,mint).setLetterSpacing(.14f);
  label(body,"Tire readings",30,white);
  connection=getSharedPreferences("adapter",MODE_PRIVATE);
  adapter=label(body,"",14,gray);
  select=new Button(this);select.setText("Choose adapter");select.setAllCaps(false);
  body.addView(select);select.setOnClickListener(v->bluetooth(PICK));
  start=new Button(this);start.setText("Connect & read");start.setAllCaps(false);
  start.setTextColor(bg);start.setBackground(box(mint));body.addView(start);
  start.setOnClickListener(v->{if(active!=null)active.cancel();else bluetooth(READ);});
  updateAdapter();
  status=label(body,"Park the car and switch the ignition on.",15,mint);
  status.setPadding(0,dp(16),0,dp(8));
  for(int i=-1;i<4;i++)row(i);
  prefs=getSharedPreferences("positions",MODE_PRIVATE);
  for(int i=0;i<4;i++)positions.sensors[i]=prefs.getString("wheel"+i,null);
  refreshWheels();
  label(body,"Tap a sensor row to set its position. Update after tire rotations.",14,mint);
  label(body,"Rows follow registration order. Verify cold pressure with a gauge against the door placard.",13,gray);
  attempt=label(body,"Maximum attempts  ·  12",14,white);
  slider=new SeekBar(this);slider.setMax(24);slider.setMin(1);slider.setProgress(12);body.addView(slider);
  slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar s,int n,boolean user){attempt.setText("Maximum attempts  ·  "+n);}
   public void onStartTrackingTouch(SeekBar s){}
   public void onStopTrackingTouch(SeekBar s){}
  });
  Button details=new Button(this);details.setText("Show diagnostic log");details.setAllCaps(false);body.addView(details);
  log=label(body,"",12,gray);log.setTypeface(android.graphics.Typeface.MONOSPACE);log.setTextIsSelectable(true);log.setVisibility(8);
  details.setOnClickListener(v->{boolean show=log.getVisibility()!=0;log.setVisibility(show?0:8);details.setText(show?"Hide diagnostic log":"Show diagnostic log");});
 }
 public void onRequestPermissionsResult(int request,String[] p,int[] results){
  if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)bluetooth(request);
  else status.setText("Allow Nearby devices in app settings to connect.");
 }
 void bluetooth(int action){
  if(active!=null)return;
  if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(permission)!=0){requestPermissions(new String[]{permission},action);return;}
  try{
   BluetoothAdapter bt=getSystemService(BluetoothManager.class).getAdapter();
   if(bt==null||!bt.isEnabled()){status.setText("Enable Bluetooth first.");return;}
   BluetoothDevice[] devices=bt.getBondedDevices().toArray(new BluetoothDevice[0]);
   if(action==READ){
    String address=connection.getString("address","");
    for(BluetoothDevice device:devices){
     if(!address.equals(device.getAddress()))continue;
     clearReadings();updateAdapter();
     select.setEnabled(false);start.setText("Cancel");slider.setEnabled(false);
     active=new Session(device,slider.getProgress());
     new Thread(active).start();
     return;
    }
    status.setText("Saved adapter is no longer paired. Pair it again or choose another adapter.");
    return;
   }
   if(devices.length==0){status.setText("Pair your adapter in Bluetooth settings first.");return;}
   String[] names=new String[devices.length];
   for(int i=0;i<names.length;i++)names[i]=devices[i].getName()+"  ·  "+devices[i].getAddress();
   new AlertDialog.Builder(this).setTitle("Select paired ELM327").setItems(names,(d,i)->{
    connection.edit().putString("address",devices[i].getAddress()).putString("label",names[i]).apply();
    clearReadings();updateAdapter();
    status.setText("Adapter saved. Tap Connect & read when parked with ignition on.");
   }).show();
  }catch(Exception e){status.setText(e.toString());}
 }
 protected void onDestroy(){if(active!=null)active.cancel();super.onDestroy();}
 class Session extends Reader implements Runnable{
  BluetoothDevice device;int count;
  volatile BluetoothSocket socket;volatile boolean cancelled,timeout;
  Handler timer=new Handler(Looper.getMainLooper());
  Runnable expire=()->{timeout=true;close();};
  Session(BluetoothDevice d,int n){device=d;count=n;}
  void close(){try{if(socket!=null)socket.close();}catch(Exception ignored){}}
  void cancel(){cancelled=true;close();}
  void status(String s){runOnUiThread(()->status.setText(s));}
  void display(){
   String[] values=new String[12];
   for(int i=0;i<4;i++){
    values[3*i]=ids[i]==null?"—":ids[i];
    values[3*i+1]=sample(pressure,i,true);values[3*i+2]=sample(temperature,i,false);
   }
   runOnUiThread(()->{for(int i=0;i<12;i++)cells[i].setText(values[i]);refreshWheels();});
  }
  String query(String cmd)throws Exception{
   if(cancelled)throw new IOException();
   long t=SystemClock.elapsedRealtime();
   timer.postDelayed(expire,2000);
   try{
    socket.getOutputStream().write((cmd+"\r").getBytes(StandardCharsets.US_ASCII));
    timer.removeCallbacks(expire);timer.postDelayed(expire,6000);
    InputStream in=socket.getInputStream();StringBuilder b=new StringBuilder();
    for(;;){
     int c=in.read();if(c<0||b.length()>8192)throw new IOException("Invalid or interrupted adapter reply.");
     if(c=='>')break;b.append((char)c);
    }
    String answer=b.toString().trim().toUpperCase(Locale.US);
    String line=cmd+"  "+(SystemClock.elapsedRealtime()-t)+" ms  "+answer.replaceAll("\\s+"," ")+"\n";
    runOnUiThread(()->log.append(line));return answer;
   }finally{timer.removeCallbacks(expire);}
  }
  public void run(){
   boolean identified=false;
   String result="Read failed";
   try{
    status("Connecting…");
    socket=device.createRfcommSocketToServiceRecord(UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"));
    if(cancelled)return;
    timer.postDelayed(expire,15000);socket.connect();timer.removeCallbacks(expire);
    status("Checking adapter…");
    if(!query("ATI").contains("ELM327"))throw new IOException("Expected an ELM327 adapter.");
    identified=true;query("ATZ");setup("ATE0");
    String info=query("ATI")+"  ·  "+query("ATRV");
    runOnUiThread(()->adapter.setText(connection.getString("label","")+"\n"+info));
    result=read(count)+"  ·  "+android.text.format.DateFormat.format("HH:mm:ss",new Date());
   }catch(Exception e){result=timeout?"Connection timed out. Check adapter and retry.":"Read failed · "+e.getMessage();}
   finally{
    timer.removeCallbacks(expire);
    if(identified&&!cancelled&&!timeout)try{query("ATZ");}catch(Exception e){result+=" · Reset unconfirmed";}
    close();String end=cancelled?"Cancelled":result;
    runOnUiThread(()->{active=null;status.setText(end);select.setEnabled(true);start.setText("Connect & read");slider.setEnabled(true);});
   }
  }
 }
}
