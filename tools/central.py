"""Validate the tested Maven repository, sign it, and publish one Central deployment."""

import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET
from zipfile import ZipFile


GROUP = "com.icecreamqaq.kvue"
MARKER = f"{GROUP}.gradle.plugin"
ARTIFACTS = (
    "kvue-runtime", "kvue-runtime-js", "kvui", "kvui-js", "kvue-codegen-core", "kvue-ksp",
    "kvue-diagnostics-core", "kvue-diagnostics-core-jvm", "kvue-diagnostics-core-js",
    "kvue-compiler-plugin", "kvue-compiler-plugin-kotlin-2.3.21", "kvue-compiler-plugin-kotlin-2.4.0",
    "kvue-gradle-plugin", MARKER,
)
REPO = Path(".gradle/kvue-demo-repository")
API = "https://central.sonatype.com/api/v1/publisher"


def release_version(tag):
    pattern = r"v\d+\.\d+\.\d+(?:-[A-Za-z0-9]+(?:[.-][A-Za-z0-9]+)*)?"
    if not re.fullmatch(pattern, tag, re.ASCII) or "SNAPSHOT" in tag.upper():
        raise argparse.ArgumentTypeError(f"Expected a tag such as v0.0.1 or v0.0.1-RC1, got {tag!r}")
    return tag[1:]


def bundle_path(version):
    return Path(f"build/central/kvue-{version}.zip")


def publications(version):
    """Select only this version. Never include repository metadata or other local builds."""
    files = []
    for artifact in ARTIFACTS:
        directory = REPO / GROUP.replace(".", "/") / artifact / version
        prefix = f"{artifact}-{version}"
        pom = directory / (prefix + ".pom")
        root = ET.parse(pom).getroot()
        coords = tuple(root.findtext("{*}" + key) for key in ("groupId", "artifactId", "version"))
        if coords != (GROUP, artifact, version):
            raise ValueError(f"Unexpected coordinates in {pom}: {coords}")
        for key in ("name", "description", "url", "licenses/license/name", "developers/developer/name", "scm/connection"):
            if not root.findtext("{*}" + key.replace("/", "/{*}")):
                raise ValueError(f"Missing {key} in {pom}")
        for dep in root.findall(".//{*}dependency"):
            if dep.findtext("{*}artifactId") in ARTIFACTS:
                if dep.findtext("{*}groupId") != GROUP or dep.findtext("{*}version") != version:
                    raise ValueError(f"KVUE dependency coordinates mismatch in {pom}")
        files.append(pom)
        if artifact == MARKER:
            target = root.findtext("{*}dependencies/{*}dependency/{*}artifactId")
            if root.findtext("{*}packaging") != "pom" or target != "kvue-gradle-plugin":
                raise ValueError(f"Invalid Gradle plugin marker: {pom}")
            continue
        suffixes = [".klib" if artifact.endswith("-js") else ".jar", ".module", "-sources.jar", "-javadoc.jar"]
        if artifact in ("kvue-runtime", "kvui", "kvue-diagnostics-core"):
            suffixes.append("-kotlin-tooling-metadata.json")
        files.extend(directory / (prefix + suffix) for suffix in suffixes)
        with ZipFile(directory / (prefix + "-sources.jar")) as sources:
            if not any(n.endswith(".kt") for n in sources.namelist()):
                raise ValueError(f"Missing Kotlin sources for {artifact}")
        with ZipFile(directory / (prefix + "-javadoc.jar")) as docs:
            if "index.html" not in docs.namelist() or not any("/" in n and n.endswith(".html") for n in docs.namelist()):
                raise ValueError(f"Missing Dokka API pages for {artifact}")
    for path in files:
        data = path.read_bytes()
        if not data or (path.suffix in (".pom", ".module") and b"-SNAPSHOT" in data):
            raise ValueError(f"Invalid release file: {path}")
        for alg in ("md5", "sha1"):
            if hashlib.new(alg, data).hexdigest() != Path(f"{path}.{alg}").read_text().strip():
                raise ValueError(f"Invalid {alg} checksum for {path}")
    return files


def bundle(version, files):
    key = os.environ.pop("SIGNING_KEY", "")
    password = os.environ.pop("SIGNING_PASSWORD", "")
    if not key or not password:
        raise ValueError("SIGNING_KEY and SIGNING_PASSWORD are required")
    output = bundle_path(version)
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as home:
        gpg = ["gpg", "--homedir", home, "--batch", "--no-tty"]
        subprocess.run(gpg + ["--import"], input=key.encode(), check=True)
        listing = subprocess.check_output(gpg + ["--with-colons", "--list-secret-keys"], text=True)
        fingerprints = [line.split(":")[9] for line in listing.splitlines() if line.startswith("fpr:")]
        if len(re.findall("^sec:", listing, re.M)) != 1 or not fingerprints:
            raise ValueError("Export exactly one signing key")
        sign = gpg + ["--local-user", fingerprints[0] + "!", "--pinentry-mode", "loopback",
                      "--passphrase-fd", "0", "--armor", "--detach-sign", "--output", "-"]
        with ZipFile(output, "w") as archive:
            for path in files:
                name = path.relative_to(REPO).as_posix()
                signature = subprocess.check_output(sign + [str(path)], input=(password + "\n").encode())
                archive.write(path, name)
                archive.writestr(name + ".asc", signature)
                for alg in ("md5", "sha1"):
                    archive.write(f"{path}.{alg}", name + "." + alg)


def request(endpoint, *args):
    username = os.environ["MAVEN_CENTRAL_USERNAME"]
    password = os.environ["MAVEN_CENTRAL_PASSWORD"]
    if not username or not password:
        raise ValueError("Missing Central Portal token credentials")
    token = base64.b64encode(f"{username}:{password}".encode()).decode()
    # Keep the derived Bearer token out of command lines and Actions logs.
    return subprocess.check_output(
        ["curl", "--silent", "--show-error", "--fail", "--max-time", "180", "--request", "POST",
         "--header", "@-", *args, f"{API}/{endpoint}"],
        input=f"Authorization: Bearer {token}\n", text=True,
    ).strip()


def publish(version):
    # A retry after an ambiguous upload could create a second deployment. Only retry status reads.
    deployment = request(f"upload?name=KVUE-{version}&publishingType=AUTOMATIC",
                         "--form", f"bundle=@{bundle_path(version)};type=application/octet-stream")
    if not re.fullmatch(r"[a-fA-F0-9-]{36}", deployment):
        raise ValueError("No valid deployment ID returned by Central")
    print(f"Central deployment {deployment}", flush=True)
    deadline = time.monotonic() + 30 * 60
    while time.monotonic() < deadline:
        status = json.loads(request(f"status?id={deployment}", "--retry", "3"))
        state = status["deploymentState"]
        print(state, flush=True)
        if state == "PUBLISHED":
            return
        if state not in ("PENDING", "VALIDATING", "VALIDATED", "PUBLISHING"):
            raise RuntimeError(f"Central {state}: {status.get('errors')}")
        time.sleep(15)
    raise TimeoutError(f"Check deployment {deployment} in Central Portal before retrying")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("version", "check", "bundle", "publish"))
    parser.add_argument("version", metavar="tag", type=release_version)
    args = parser.parse_args()
    if args.action == "version":
        print(args.version)
    elif args.action == "publish":
        publish(args.version)
    else:
        payload = publications(args.version)
        print(f"Verified {len(ARTIFACTS)} publications and {len(payload)} files for KVUE {args.version}")
        if args.action == "bundle":
            bundle(args.version, payload)
