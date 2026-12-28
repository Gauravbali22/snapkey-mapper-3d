#!/bin/bash
# par.sh [test,names]  - whole suite in 4 processes, or only the named tests
S=${SNAPKEY_WORK:?cartella di lavoro}; W=$S/w; R=$S/tools/rt; O=$W/t_par; cd $W; unset JAVA_TOOL_OPTIONS_X
rm -rf $O; mkdir -p $O/com/android/tools; J=$W/out/test.jar
if [ ! -f $J ] || [ $W/out/new.jar -nt $J ]; then cp $W/out/new.jar $J; zip -q -d $J 'org/conscrypt/*' 'org/bouncycastle/*' >/dev/null; fi
printf 'android_merged_manifest=%s/AndroidManifest.xml\nandroid_merged_assets=%s/assets\nandroid_resource_apk=%s\nandroid_custom_package=io.github.damienllado.snapkeymapper\n' $W/out/apk $W/out/apk $W/out/final.apk > $O/com/android/tools/test_config.properties
javac -nowarn -Xlint:none -d $O -cp "$J:$(ls $R/lib/*.jar | tr '\n' ':')$W/lib/android.jar" $W/t/io/github/damienllado/snapkeymapper/*.java 2>&1 | grep -v 'Picked\|Note'
[ -f $O/io/github/damienllado/snapkeymapper/Part.class ] || { echo "i test non compilano"; exit 1; }
export PATH=$W/bin:$PATH; N=4; [ -n "$1" ] && N=1
for i in $(seq 0 $((N-1))); do ( export FAKE_LOG=$W/fake_p$i.log; touch $FAKE_LOG; cd $O; timeout 540 java -XX:+UnlockDiagnosticVMOptions -XX:-BytecodeVerificationRemote -XX:-BytecodeVerificationLocal -XX:ActiveProcessorCount=2 -Xmx2600m -Drobolectric.offline=true -Drobolectric.dependency.dir=$R/sdkjars -cp "$O:$J:$R/lib/*:$W/lib/android.jar" io.github.damienllado.snapkeymapper.Part $i $N $1 > $W/part$i.txt 2>&1 ) & done; wait
for i in $(seq 0 $((N-1))); do grep '^PART' part$i.txt || { echo "PART $i senza esito"; tail -5 part$i.txt; }; done
for i in $(seq 0 $((N-1))); do grep -E -A5 '^[0-9]+\) ' part$i.txt | grep -vE '^\s+at (org.junit|jdk|java)' | cut -c1-420; done
