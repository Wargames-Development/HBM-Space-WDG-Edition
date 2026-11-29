#!/usr/bin/env python3
"""Run the compiled MOP fuse against recording terrain and protection fixtures."""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
java = Path(os.environ["JAVA_HOME"]) / "bin" if "JAVA_HOME" in os.environ else Path(shutil.which("javac")).parent
wrapper = root / ("gradlew.bat" if os.name == "nt" else "gradlew")
with tempfile.TemporaryDirectory(prefix="hbm-mop-") as directory:
    work = Path(directory)
    classpath = work / "classpath.txt"
    init = work / "checks.gradle"
    init.write_text("allprojects { afterEvaluate { task mopChecksClasspath { doLast { new File('" +
                    classpath.as_posix() + "').text = sourceSets.main.runtimeClasspath.asPath } } } }")
    subprocess.run([str(wrapper), "compileJava", "mopChecksClasspath", "--offline", "--no-daemon",
                    "--console=plain", "--init-script", str(init)], cwd=root, check=True)
    cp = classpath.read_text()
    stub = work / "api/hbm/wgc/Integrations.java"
    stub.parent.mkdir(parents=True)
    stub.write_text("""package api.hbm.wgc;
import java.util.UUID;
import net.minecraft.world.World;
import net.minecraft.world.ChunkCoordIntPair;
public final class Integrations {
    public static int deniedX = Integer.MIN_VALUE, protectedX = Integer.MIN_VALUE;
    public static boolean canTargetChunkWGC(UUID owner, World world, ChunkCoordIntPair chunk) { return true; }
    public static boolean canExplodeBlockWGC(UUID owner, World world, int x, int z) { return x != deniedX; }
    public static boolean isBunkerBusterProtected(World world, int x, int y, int z) { return x == protectedX; }
    public static double bunkerBusterResistance(World world, int x, int y, int z, double resistance) { return resistance; }
}
""")
    subprocess.run([str(java / "javac"), "-cp", cp, "-d", str(work), str(stub),
                    str(root / "tools/tests/MopFuseChecks.java")], check=True)
    (work / "logs").mkdir()
    result = subprocess.run([str(java / "java"), "-cp", str(work) + os.pathsep + cp, "MopFuseChecks"], cwd=work)
    if result.returncode:
        raise SystemExit(result.returncode)
