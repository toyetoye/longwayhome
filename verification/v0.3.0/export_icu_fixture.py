#!/usr/bin/env python3
"""Export a real checkpoint and Java-evaluated, source-derived traffic regexes.

Pass --classes pointing to compiled core classes. Java helper sources/classes are
temporary and never enter the application or Gradle's verification source tree.
"""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parent.parent
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--classes", type=Path, default=PROJECT / "core/build/classes/java/main")
parser.add_argument("--java", default="java")
parser.add_argument("--javac", default="javac")
args = parser.parse_args()
source_file = PROJECT / "core/src/main/java/com/sprocky/longwayhome/core/TrafficSimulation.java"
source = source_file.read_bytes()
expressions = [line.split("Pattern.compile(", 1)[1].rsplit(").matcher(json)", 1)[0]
               for line in source.decode().splitlines() if "Pattern.compile(" in line]
if len(expressions) != 2:
    raise RuntimeError("Traffic pattern inventory changed; review native ICU coverage")
with tempfile.TemporaryDirectory(prefix="journey-icu-export-") as temporary:
    folder = Path(temporary)
    helper = """import com.sprocky.longwayhome.core.JourneySimulation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
public final class CheckpointFixture {
  public static void main(String[] args) throws Exception {
    JourneySimulation world = new JourneySimulation();
    double seconds = 35.3, dt = 1.0 / 60;
    for (double t = 0; t < seconds - 1e-9; t += dt) world.advance(Math.min(dt, seconds - t), false, 50);
    Path output = Path.of(args[0]);
    Files.writeString(output.resolve("checkpoint35.3.json"), world.toJson());
    String[] patterns = {""" + ", ".join(expressions) + """};
    Files.writeString(output.resolve("vehicle-pattern.txt"), patterns[0]);
    Files.writeString(output.resolve("junction-pattern.txt"), patterns[1]);
  }
}
"""
    java_file = folder / "CheckpointFixture.java"
    java_file.write_text(helper)
    subprocess.run([args.javac, "-source", "17", "-target", "17", "-cp", str(args.classes.resolve()),
                    "-d", str(folder), str(java_file)], check=True)
    subprocess.run([args.java, "-cp", str(folder) + ":" + str(args.classes.resolve()),
                    "CheckpointFixture", str(folder)], check=True)
    (HERE / "checkpoint35.3.json").write_bytes((folder / "checkpoint35.3.json").read_bytes())
    exported = {"source_file": str(source_file.relative_to(PROJECT)),
                "source_sha256": hashlib.sha256(source).hexdigest(), "fixture_seconds": 35.3,
                "patterns": {name: {"java_expression": expression,
                    "runtime": (folder / (name + "-pattern.txt")).read_text()}
                    for name, expression in zip(("vehicle", "junction"), expressions)}}
    (HERE / "patterns.json").write_text(json.dumps(exported, indent=2) + "\n")
    (HERE / "CheckpointFixture.java.txt").write_text(helper)
print("Exported current source patterns and production checkpoint for native ICU verification")
