#!/usr/bin/env python3
"""Run the same synthetic QA harness against each source tree, no network or SDK."""
from pathlib import Path
import sys,tempfile,subprocess,shutil
root=Path(sys.argv[1]).resolve()
qa=Path(__file__).resolve().parent
src=root/'app/src/main/java/cn/local/stackassist'
units='DeepPlan Execution MultiTap ColorReference Vision Planner Underlay Forecast AutoPlay Tempo'.split()
with tempfile.TemporaryDirectory() as work:
    subprocess.run((["javac"] if shutil.which("javac") else ["java","-m","jdk.compiler/com.sun.tools.javac.Main"])+['-encoding','UTF-8','-d',work,*[str(src/(n+'.java')) for n in units],str(qa/'IndependentQA.java'),str(root/'tests/EngineTest.java'),str(root/'tests/StrategyTrial.java')],check=True)
    subprocess.run(['java','-Xmx256m','-cp',work,'cn.local.stackassist.IndependentQA',*sys.argv[2:]],check=True)
