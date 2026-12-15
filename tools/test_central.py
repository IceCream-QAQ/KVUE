import argparse
import base64
import json
import os
from pathlib import Path
import subprocess
import unittest
from unittest.mock import patch

import central


class CentralTest(unittest.TestCase):
    def test_central_coordinates_match_verified_namespace(self):
        self.assertEqual(central.GROUP, "com.icecreamqaq.kvue")
        self.assertEqual(central.MARKER, "com.icecreamqaq.kvue.gradle.plugin")
        for artifact in central.ARTIFACTS:
            self.assertEqual(artifact, artifact.lower())

    def test_release_tags(self):
        for version in ("0.0.1", "1.0.0-RC1", "12.3.40-beta.2"):
            self.assertEqual(central.release_version("v" + version), version)
        for invalid in ("1.0.0", "v1.2", "v1.2.3-SNAPSHOT", "v1.2.3-snapshot", "v1.2.3/foo", "v1.2.3\n"):
            with self.subTest(tag=invalid), self.assertRaises(argparse.ArgumentTypeError):
                central.release_version(invalid)

    def test_snapshot_versions(self):
        script = Path(__file__).with_name("snapshot-version.sh")
        for base, expected in (
            ("0.0.1", "0.0.1-SNAPSHOT"),
            ("1.0.0-RC1", "1.0.0-RC1-SNAPSHOT"),
            ("1.2.3-SNAPSHOT", "1.2.3-SNAPSHOT"),
            ("1.2.3-snapshot-SNAPSHOT", "1.2.3-SNAPSHOT"),
        ):
            with self.subTest(base=base), patch.dict(os.environ, ORG_GRADLE_PROJECT_kvueVersion=base):
                # CNB passes the exact output through to Gradle, including any trailing newline.
                self.assertEqual(subprocess.check_output(["bash", script], text=True), expected)

    @patch.dict(os.environ, MAVEN_CENTRAL_USERNAME="test-user", MAVEN_CENTRAL_PASSWORD="test-password")
    @patch("central.subprocess.check_output", return_value="response\n")
    def test_credentials_are_sent_via_stdin(self, curl):
        self.assertEqual(central.request("status?id=example"), "response")
        token = base64.b64encode(b"test-user:test-password").decode()
        self.assertEqual(curl.call_args.kwargs["input"], f"Authorization: Bearer {token}\n")
        self.assertNotIn(token, " ".join(curl.call_args.args[0]))

    @patch("central.time.sleep")
    @patch("central.request")
    def test_upload_once_and_wait_until_published(self, request, sleep):
        deployment = "f36672b1-6c4f-4c31-bd9f-a32e8d4f6778"
        states = ["PENDING", "VALIDATING", "VALIDATED", "PUBLISHING", "PUBLISHED"]
        request.side_effect = [deployment] + [json.dumps({"deploymentState": s}) for s in states]
        central.publish("1.2.3")
        upload, *polls = request.call_args_list
        self.assertIn("publishingType=AUTOMATIC", upload.args[0])
        self.assertEqual([call.args[0] for call in polls], [f"status?id={deployment}"] * len(states))
        self.assertEqual(sleep.call_count, len(states) - 1)

    @patch("central.request")
    def test_validation_failure_reports_the_reason(self, request):
        request.side_effect = [
            "f36672b1-6c4f-4c31-bd9f-a32e8d4f6778",
            json.dumps({"deploymentState": "FAILED", "errors": {"kvui": ["bad signature"]}}),
        ]
        with self.assertRaisesRegex(RuntimeError, "bad signature"):
            central.publish("1.2.3")
        self.assertEqual(request.call_count, 2)

    @patch("central.time.monotonic", side_effect=[0, 3600])
    @patch("central.request", return_value="f36672b1-6c4f-4c31-bd9f-a32e8d4f6778")
    def test_timeout_does_not_reupload(self, request, clock):
        with self.assertRaisesRegex(TimeoutError, request.return_value):
            central.publish("1.2.3")
        request.assert_called_once()


if __name__ == "__main__":
    unittest.main(buffer=True)
