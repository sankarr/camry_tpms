set -eu
b=android-14
a=android-34/android.jar
java -jar ecj.jar -8 -proc:none -cp "$a" -d classes Main.java Reader.java Positions.java
$b/d8 --min-api 26 --lib "$a" --output dex classes/app/camry/tirecheck/*.class
$b/aapt package -f -M AndroidManifest.xml -S res -I "$a" -F raw.apk
zip -qj raw.apk dex/classes.dex
$b/zipalign -f 4 raw.apk aligned.apk
mkdir -p ../output
out=../output/CamryTPMS-1.2.apk
$b/apksigner sign --v4-signing-enabled false --ks "${KEYSTORE:-local.jks}" --ks-pass env:PASS --out "$out" aligned.apk
$b/apksigner verify --verbose "$out"
