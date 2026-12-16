# Camry TPMS 1.2

Camry TPMS reads tire pressure (psi), temperature (°F), and four sensor IDs through a Bluetooth ELM327 adapter. Each scan captures one set of readings. The app remembers which wheel you assigned to each sensor ID.

It works on cheap sensors like this: https://www.amazon.com/dp/B0G69W8NP3

I don't think I could find other apps that actually pulled the data correctly on the super cheap ELM327 clones. 


## Before you start

- Use Android 8.0 or later and an ELM327 that supports Bluetooth Classic serial (SPP), raw CAN frames, and receive filtering. BLE-only and Wi-Fi adapters are unsupported.
- The app uses the Toyota diagnostic requests from the original Camry PowerShell script. Compatibility varies by vehicle and adapter. Tests used simulated replies. Physical vehicle testing remains open.
- Park before using the app. Check cold tire pressures with a gauge against the driver's door placard. Keep following the vehicle's TPMS warnings.

## Install and read

1. Open `CamryTPMS-1.2.apk` on your phone. If you downloaded the APK ZIP, extract it first. If Android prompts you, allow installation from the app opening the file. You can revoke that permission afterward.
2. Plug the adapter into the vehicle's OBD-II port and turn the ignition on.
3. Pair the adapter in Android Bluetooth settings. Close other diagnostic apps using it.
4. Open **Camry TPMS** and tap **Choose adapter**. Grant **Nearby devices** access if prompted, then select the paired adapter.
5. Tap **Connect & read** and wait for **Read complete**. Repeat this step for each new scan, including after reopening the app.

The app remembers the paired device by Bluetooth address on this phone. To switch devices, tap **Choose adapter** again. If the device is no longer paired, pair it again in Android settings. The app never switches to a different device automatically.

## Save wheel positions

Rows follow the vehicle's sensor registration order. The first row could be any wheel. Confirm each physical sensor ID using your tire service records or a TPMS tool before assigning it.

1. Tap a row marked **Set** and choose **Front left**, **Front right**, **Rear left**, or **Rear right**. Left and right are from the perspective of someone facing forward in the car.
2. Repeat for the remaining sensors. The app saves each choice immediately on this phone. The label follows the ID even if the registration order changes.
3. After rotating tires, tap a labeled row and choose its new position. If both sensors already have positions, review the proposed **Swap**. For example, moving the front-left sensor to an occupied rear-left position moves the other sensor to front left.
4. For a new sensor, choose its occupied position and confirm **Replace**. Choose **Unassigned** to clear a label.

These labels only affect the app. Register replacement sensors with the vehicle separately. Clearing app storage or uninstalling removes saved positions. The app requests no internet access.

## Troubleshooting

| What you see | What to check |
| --- | --- |
| Adapter missing or connection timed out | Check power, Bluetooth pairing, Nearby devices access, and whether another app is connected. |
| No engine response | Check ignition and the OBD-II connection. |
| Raw CAN or receive filter test failed | Check adapter support for raw CAN and receive filtering. The app stops before querying TPMS if this check fails. |
| Incomplete replies | Increase **Maximum attempts** from the default 12 to 24 and scan again. More attempts can take longer. |
| A dash in a measurement column | The app has no reading for that field. |
| N/A | The vehicle returned a reserved value of 00 or FF. Do not interpret it as zero pressure. |
| Row cannot be selected | Wait for the ID scan to finish. Missing, duplicate, all-zero, and all-F IDs disable assignment. |

Tap **Show diagnostic log** to inspect commands, responses, and timings. Copy any useful lines before starting another scan, which clears the log. Remove sensor IDs before posting logs publicly.

## Source files

| File | Purpose |
| --- | --- |
| `Main.java` | Android interface, Bluetooth connection, and local storage |
| `Reader.java` | ELM327 setup, frame parsing, retries, and unit conversion |
| `Positions.java` | Sensor lookup, swaps, and replacements |
| `Check.java` | Simulated replies and assignment tests |
| `AndroidManifest.xml`, `res/` | Android configuration, permissions, and icon |
| `build.sh` | Compile, package, sign, and verify the APK |

## Build from source

Extract to a separate directory. This is a command-line Java project.
On Linux install JDK 21, zip, Android SDK Platform 34 and Build Tools 34.0.0.
Set ANDROID_HOME to your SDK directory. From the extracted directory run these commands in Bash.

```bash
ln -s "$ANDROID_HOME/build-tools/34.0.0" android-14
ln -s "$ANDROID_HOME/platforms/android-34" android-34
curl -fsSL https://repo.maven.apache.org/maven2/org/eclipse/jdt/ecj/3.37.0/ecj-3.37.0.jar -o ecj.jar
mkdir -p classes dex tests
java -jar ecj.jar -8 -proc:none -d tests Reader.java Positions.java Check.java
java -ea -cp tests app.camry.tirecheck.Check
# Generate your own signing key once. Use the same password for the key and store.
keytool -genkeypair -keystore local.jks -alias camry -keyalg RSA -validity 10000 -dname CN=CamryTPMS
read -rs -p "Keystore password: " PASS
export PASS
bash build.sh
unset PASS
```

Find the APK in ../output. Keep the key private and reuse it for updates.
Android requires the same certificate to update an existing installation.
A new key requires uninstalling the original app first, which erases saved positions.
Record your assignments beforehand or use a separate device.
