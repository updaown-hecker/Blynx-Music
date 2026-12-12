import io
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import sync


class ReleaseTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.manifest = self.root / 'android.json'
        self.old = json.dumps(dict(tag_name='v1.2.13', versionCode=115))
        self.manifest.write_text(self.old)
        self.candidate = dict(tag_name='v1.2.14', draft=False, target_commitish='1' * 40)
        self.enterContext(patch.object(sync, 'DATA', self.root))
        self.api = self.enterContext(patch.object(sync, 'api', return_value=[self.candidate]))

    def tearDown(self):
        self.assertEqual(self.manifest.read_text(), self.old)

    def test_failed_ci(self):
        self.api.side_effect = [[self.candidate], {'workflow_runs': []}]
        sync.sync()

    def test_outage(self):
        self.api.side_effect = OSError('offline')
        with self.assertRaises(OSError):
            sync.sync()

    def test_ignore_old_and_non_android_tags(self):
        self.api.return_value = [dict(tag_name=t, draft=False) for t in ['v1.2.12', 'v1.3.1-linux', 'ios-abc']]
        sync.sync()
        self.api.assert_called_once()

    def test_bad_checksum(self):
        self.candidate['assets'] = [dict(name=n, size=3) for n in ('SHA256SUMS.txt','Blynx-Music-v1.2.14-arm64-v8a.apk')]
        with patch.object(sync, 'passed', return_value=True), patch.object(sync, 'get', side_effect=lambda _: io.BytesIO(b'bad')):
            with self.assertRaisesRegex(ValueError, 'Checksum mismatch'):
                sync.sync()
        self.assertFalse((self.root / 'files/v1.2.14').exists())

    def test_wrong_certificate(self):
        with patch.object(sync.subprocess, 'check_output', return_value='Signer #1 certificate SHA-256 digest: wrong'):
            with self.assertRaisesRegex(ValueError, 'certificate'):
                sync.verify('fake.apk', 'v1.2.14', 'vip.blynx.music')
