"""Run artillery impact checks with WGCore in an isolated, local Forge server using cached Java 8 dependencies."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile

root = Path(__file__).resolve().parents[1]
java = Path(os.environ["JAVA_HOME"]) / "bin"
start = Path.home() / ".gradle/caches/minecraft/net/minecraftforge/forge/1.7.10-10.13.4.1614-1.7.10/start"
with tempfile.TemporaryDirectory(prefix="ntm-artillery-") as tmp:
    world = Path(tmp)
    cpfile = world / "classpath.txt"
    init = world / "classpath.gradle"
    init.write_text("allprojects { afterEvaluate { task artilleryClasspath { doLast { new File(" +
                    repr(str(cpfile)) + ").text = (sourceSets.main.runtimeClasspath + "
                    "sourceSets.main.compileClasspath.filter { it.name.startsWith('OpenComputers-') }).asPath } } } }")
    subprocess.run([str(root / "gradlew"), "classes", "artilleryClasspath", "--offline", "--no-daemon",
                    "--init-script", str(init)], cwd=root, check=True)
    cp = cpfile.read_text() + os.pathsep + str(start)
    if os.environ.get("WGCORE_TEST_JAR"):
        alternate = Path(os.environ["WGCORE_TEST_JAR"]).resolve(strict=True)
        cp = os.pathsep.join(str(alternate) if Path(entry).name.startswith("WGCore-") else entry
                             for entry in cp.split(os.pathsep))
        assert str(alternate) in cp
    (world / "classes").mkdir()
    (world / "mods").mkdir()
    sources = ["ArtilleryChecks.java", "SatelliteChecks.java"]
    log = root / "build/artillery-test.log"
    # With MCHELI_TEST_CONTENT pointing at an assets/mcheli folder, exercise both real mods.
    if os.environ.get("MCHELI_TEST_CONTENT"):
        content = Path(os.environ["MCHELI_TEST_CONTENT"]).resolve(strict=True)
        (world / "config").mkdir()
        (world / "config/mcheli.cfg").touch()
        mch = root.parent / "SRC-MCHELI-R-WDG-Edition"
        subprocess.run([str(mch / "gradlew"), "classes", "--offline", "--no-daemon"], cwd=mch, check=True)
        mod = world / "mcheli"
        shutil.copytree(mch / "build/classes/java/main/mcheli", mod / "mcheli")
        for folder in ["tanks", "ships", "weapons"]:
            dest = mod / "assets/mcheli" / folder
            dest.mkdir(parents=True)
            for definition in (content / folder).glob("*.txt"):
                shutil.copy2(definition, dest)
        cp += os.pathsep + str(mod)
        shutil.copytree(content / "lang", mod / "assets/mcheli/lang")
        # Supply MCHELI's optional FMUR entity types without starting FMUR's separate network listener.
        with zipfile.ZipFile(next((mch / "lib").glob("FMUR-WDG-Edition-*.jar"))) as fmur:
            for name in fmur.namelist():
                if name.startswith(("com/flansmod/common/mob/", "com/flansmod/common/guns/")) and name.endswith(".class"):
                    fmur.extract(name, mod)
        sources = ["MineChecks.java"]
        log = root / "build/mine-test.log"
    subprocess.run([str(java / "javac"), "-cp", cp, "-d", "classes"] +
                   [str(root / "tools/tests" / name) for name in sources], cwd=world, check=True)
    subprocess.run([str(java / "jar"), "cf", "mods/checks.jar", "-C", "classes", "."], cwd=world, check=True)
    # Forge strips the optional OpenComputers interfaces at runtime.
    cp = os.pathsep.join(entry for entry in cp.split(os.pathsep) if not Path(entry).name.startswith("OpenComputers-"))
    (world / "eula.txt").write_text("eula=true\n")
    (world / "server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\n"
                                             "level-type=FLAT\ngenerate-structures=false\nview-distance=2\n")
    for name in ["banned-players", "banned-ips", "ops", "whitelist"]:
        (world / (name + ".json")).write_text("[]")
    with log.open("w") as out:
        result = subprocess.run([str(java / "java"), "-Xmx2G", "-cp", cp, "GradleStartServer", "nogui"],
                                cwd=world, stdout=out, stderr=subprocess.STDOUT, timeout=150)
    if result.returncode or not (world / "passed").exists():
        raise RuntimeError("Forge checks failed. See " + str(log))
    print((world / "passed").read_text())
