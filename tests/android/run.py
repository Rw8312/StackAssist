"""Optional offline Robolectric tests. Pass a directory with the test dependency JARs."""
from pathlib import Path
import os, shutil, subprocess, tempfile, sys, xml.etree.ElementTree as ET
here=Path(__file__).resolve().parent
root=here.parents[1]
compiler=['javac'] if shutil.which('javac') else ['java','-m','jdk.compiler/com.sun.tools.javac.Main']
if len(sys.argv) not in (2,3):sys.exit('Usage: python3 tests/android/run.py DIRECTORY_OF_TEST_JARS [OTHER_BUILT_PROJECT]')
jars=Path(sys.argv[1]).resolve()
apk=root/'build/StackAssist.apk'
classes=root/'build/classes.jar'
if not apk.is_file() or not classes.is_file():sys.exit('Run build.py first.')
if not (jars/'android-all-15-robolectric-12650502.jar').is_file():sys.exit('Need Android 15 android-all and Robolectric dependencies. See README.md.')
src=root/'app/src/main'
with tempfile.TemporaryDirectory() as d:
    t=Path(d)
    (t/'extras').mkdir()
    properties=t/'com/android/tools/test_config.properties'
    properties.parent.mkdir(parents=True)
    values={'android_merged_manifest':src/'AndroidManifest.xml','android_merged_resources':src/'res',
            'android_merged_assets':t/'extras','android_custom_package':ET.parse(src/'AndroidManifest.xml').getroot().attrib['package'],'android_resource_apk':apk}
    properties.write_text(''.join(k+'='+str(v).replace(os.sep,'/')+'\n' for k,v in values.items()),encoding='utf8')
    cp=os.pathsep.join(map(str,[t,classes,*sorted(jars.glob('*.jar'))]))
    subprocess.run(compiler+['-proc:none','-encoding','UTF-8','-cp',cp,'-d',d,*sorted(here.glob('*.java'))],check=True)
    if len(sys.argv)==3:
        other=Path(sys.argv[2]).resolve()
        values['android_resource_apk']=other/'build/StackAssist.apk'
        values['android_merged_manifest']=other/'app/src/main/AndroidManifest.xml'
        values['android_merged_resources']=other/'app/src/main/res'
        values['android_custom_package']=ET.parse(values['android_merged_manifest']).getroot().attrib['package']
        properties.write_text(''.join(k+'='+str(v).replace(os.sep,'/')+'\n' for k,v in values.items()),encoding='utf8')
        cp=cp.replace(str(classes),str(other/'build/classes.jar'))
    cases=['cn.local.stackassist.StartTest','cn.local.stackassist.ServiceTest','cn.local.stackassist.RecoveryTest','cn.local.stackassist.WindowHandoffTest','cn.local.stackassist.SingleInputTest']
    subprocess.run(['java','-Xmx1024m' ,'-Drobolectric.usePreinstrumentedJars=false','-Drobolectric.offline=true',
        '-Drobolectric.dependency.dir='+str(jars),'-cp',cp,'org.junit.runner.JUnitCore',
        *(cases if len(sys.argv)==2 else cases[-1:])],check=True)
