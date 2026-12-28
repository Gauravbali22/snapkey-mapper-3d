#!/bin/bash
# run.sh <jar> <apk> <decoded dir> <name>
S=${SNAPKEY_WORK}; R=$S/tools/rt; O=$S/w/t_$4; rm -rf $O; mkdir -p $O/com/android/tools
cat > $O/com/android/tools/test_config.properties <<X
android_merged_manifest=$3/AndroidManifest.xml
android_merged_assets=$3/assets
android_resource_apk=$2
android_custom_package=io.github.damienllado.snapkeymapper
X
CP="$1:$R/lib/*"
javac -nowarn -Xlint:none -d $O -cp "$1:$(ls $R/lib/*.jar | tr '\n' ':')$S/w/lib/android.jar" ${T:-$S/w/t/io/github/damienllado/snapkeymapper/AppTest.java} 2>&1 | grep -v 'Picked\|Note' 
export FAKE_LOG=$S/w/fake_$4.log; touch $FAKE_LOG; export PATH=$S/w/bin:$PATH
cd $O && java -XX:+UnlockDiagnosticVMOptions -XX:-BytecodeVerificationRemote -XX:-BytecodeVerificationLocal -Xmx4g -Drobolectric.offline=true -Drobolectric.dependency.dir=$R/sdkjars -cp "$O:$CP:$S/w/lib/android.jar" org.junit.runner.JUnitCore io.github.damienllado.snapkeymapper.${C:-AppTest} 2>&1 | grep -v Picked
