#!/usr/bin/env python3
"""Run compatibility regressions against compiled HBM and Minecraft classes.

Requires Java 8 via JAVA_HOME (or PATH), Python 3, and cached Gradle dependencies.
No game/server is launched. Forge lifecycle/world behavior still needs live QA.
"""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
java = Path(os.environ["JAVA_HOME"]) / "bin" if "JAVA_HOME" in os.environ else Path(shutil.which("javac") or "javac").parent
with tempfile.TemporaryDirectory(prefix="hbm-integration-") as directory:
    work = Path(directory)
    classpath = work / "classpath.txt"
    init = work / "test.init.gradle"
    # Launch pads implement an optional OpenComputers interface stripped by Forge in game.
    init.write_text("allprojects { afterEvaluate { task writeCompatibilityClasspath { doLast { "
                    "def oc = sourceSets.main.compileClasspath.filter { it.name.startsWith('OpenComputers-') }; "
                    "new File(" + repr(str(classpath)) + ").text = (sourceSets.main.runtimeClasspath + oc).asPath } } } }")
    wrapper = root / ("gradlew.bat" if os.name == "nt" else "gradlew")
    subprocess.run([str(wrapper), "compileJava", "writeCompatibilityClasspath", "--offline", "--no-daemon", "--init-script", str(init)], cwd=root, check=True)
    cp = classpath.read_text()
    subprocess.run([str(java / "javac"), "-cp", cp, "-d", str(work), str(root / "tools/tests/IntegrationChecks.java")], check=True)
    (work / "logs").mkdir()
    subprocess.run([str(java / "java"), "-cp", str(work) + os.pathsep + cp, "IntegrationChecks"], cwd=work, check=True)
    # Use a recording backend only in the second JVM, after the real integration checks.
    stub = work / "Integrations.java"
    stub.write_text("""package api.hbm.wgc;
import java.util.UUID;
import net.minecraft.world.World;
public final class Integrations {
    public static UUID owner;
    public static int x, z, calls;
    public static boolean allow;
    public static boolean canTargetBlockWGC(UUID party, World world, int tx, int ty, int tz) {
        owner = party; x = tx; z = tz; calls++;
        return allow;
    }
}
""")
    subprocess.run([str(java / "javac"), "-cp", cp, "-d", str(work), str(stub),
                    str(root / "tools/tests/RadioLaunchChecks.java")], check=True)
    subprocess.run([str(java / "java"), "-cp", str(work) + os.pathsep + cp, "RadioLaunchChecks"], cwd=work, check=True)
