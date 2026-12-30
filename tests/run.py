from pathlib import Path
import subprocess, shutil, tempfile
root=Path(__file__).resolve().parents[1]
src=root/'app/src/main/java/cn/local/stackassist'
compiler=['javac'] if shutil.which('javac') else ['java','-m','jdk.compiler/com.sun.tools.javac.Main']
with tempfile.TemporaryDirectory() as d:
    subprocess.run(compiler+['-encoding','UTF-8','-d',d,src/'Vision.java',src/'Planner.java',root/'tests/EngineTest.java'],check=True)
    subprocess.run(['java','-cp',d,'cn.local.stackassist.EngineTest'],check=True)
