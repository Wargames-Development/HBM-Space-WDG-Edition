"""Run the Vacuum Assembler checks in an isolated, local Forge server using cached Java 8 dependencies."""
import os
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
java = Path(os.environ["JAVA_HOME"]) / "bin"
start = Path.home() / ".gradle/caches/minecraft/net/minecraftforge/forge/1.7.10-10.13.4.1614-1.7.10/start"
with tempfile.TemporaryDirectory(prefix="ntm-vacuum-") as tmp:
    world = Path(tmp)
    cpfile = world / "classpath.txt"
    init = world / "classpath.gradle"
    init.write_text("allprojects { afterEvaluate { task vacuumClasspath { doLast { new File(" +
                    repr(str(cpfile)) + ").text = sourceSets.main.runtimeClasspath.asPath } } } }")
    subprocess.run([str(root / "gradlew"), "classes", "vacuumClasspath", "--offline",
                    "--init-script", str(init)], cwd=root, check=True)
    cp = cpfile.read_text() + os.pathsep + str(start)
    (world / "classes").mkdir()
    (world / "mods").mkdir()
    examples = (root / "docs/vacuum-assembler.md").read_text().split("```json")[1:]
    (world / "construction.json").write_text(examples[0].split("```")[0])
    (world / "example.json").write_text(examples[1].split("```")[0])
    subprocess.run([str(java / "javac"), "-cp", cp, "-d", "classes",
                    str(root / "tools/tests/VacuumAssemblerChecks.java")], cwd=world, check=True)
    subprocess.run([str(java / "jar"), "cf", "mods/checks.jar", "-C", "classes", "."], cwd=world, check=True)
    (world / "eula.txt").write_text("eula=true\n")
    (world / "server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\n"
                                             "level-type=FLAT\ngenerate-structures=false\nview-distance=2\n")
    for name in ["banned-players", "banned-ips", "ops", "whitelist"]:
        (world / (name + ".json")).write_text("[]")
    log = root / "build/vacuum-assembler-test.log"
    with log.open("w") as out:
        result = subprocess.run([str(java / "java"), "-Xmx2G", "-cp", cp, "GradleStartServer", "nogui"],
                                cwd=world, stdout=out, stderr=subprocess.STDOUT, timeout=150)
    if result.returncode or not (world / "passed").exists():
        raise RuntimeError("Vacuum Assembler checks failed. See " + str(log))
    print((world / "passed").read_text())
