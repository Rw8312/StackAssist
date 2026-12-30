#!/usr/bin/env python3
"""Compile and run independent host tests against an exact built source tree."""
from pathlib import Path
import sys,subprocess,shutil,tempfile,os
here=Path(__file__).resolve().parent
if len(sys.argv) != 3: sys.exit('Usage: python3 run_window.py BUILT_PROJECT DIRECTORY_OF_TEST_JARS')
root=Path(sys.argv[1]).resolve();jars=Path(sys.argv[2]).resolve();src=root/'app/src/main'
if not (root/'build/StackAssist.apk').is_file() or not (root/'build/classes.jar').is_file(): sys.exit('Build the project before testing.')
compiler=['javac'] if shutil.which('javac') else ['java','-m','jdk.compiler/com.sun.tools.javac.Main']
with tempfile.TemporaryDirectory() as d:
    t=Path(d);(t/'extras').mkdir();props=t/'com/android/tools/test_config.properties';props.parent.mkdir(parents=True)
    import xml.etree.ElementTree as ET
    package=ET.parse(src/'AndroidManifest.xml').getroot().attrib['package']
    values={'android_merged_manifest':src/'AndroidManifest.xml','android_merged_resources':src/'res','android_merged_assets':t/'extras','android_custom_package':package,'android_resource_apk':root/'build/StackAssist.apk'}
    props.write_text(''.join(k+'='+str(v).replace(os.sep,'/')+'\n' for k,v in values.items()),encoding='utf8')
    cp=os.pathsep.join(map(str,[t,root/'build/classes.jar',*sorted(jars.glob('*.jar'))]))
    subprocess.run(compiler+['-proc:none','-encoding','UTF-8','-cp',cp,'-d',d,*sorted(p for p in (root/'tests/android').glob('*.java') if p.name != 'WindowHandoffTest.java'),here/'WindowHandoffTest.java'],check=True)
    subprocess.run(['java','-Xmx1024m','-Drobolectric.usePreinstrumentedJars=false','-Drobolectric.offline=true','-Drobolectric.dependency.dir='+str(jars),'-cp',cp,'org.junit.runner.JUnitCore','cn.local.stackassist.WindowHandoffTest'],check=True)
