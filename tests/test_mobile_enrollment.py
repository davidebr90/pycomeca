import json
import time
import unittest
from unittest.mock import Mock, patch
from types import SimpleNamespace
import importlib.util
from pathlib import Path

path = Path(__file__).resolve().parents[1] / "android-lab/src/main/python/lab.py"
spec = importlib.util.spec_from_file_location("vip_lab", path)
lab = importlib.util.module_from_spec(spec)
spec.loader.exec_module(lab)


class EnrollmentTests(unittest.TestCase):
    def setUp(self):
        self.auth = json.dumps(dict(device="mock_device", oauth="mock_session", expires=time.time()+300))
        self.conn = dict(ownerAuthId="example", ownerUuid="mock_device", tag="VIP_CONNECTION",
                         metadata={"model-id":"MSVF"}, name="test")
        self.user = dict(self.conn, tag="VIP_ACTIVATION", name="test_a",
                         metadata={"user-description":"Sample", "user-activated":True})
        self.rows = [self.user]
        self.device = {"viper-p2p":{"http":{"duuid":"mock_device"}},
                       "viper-server":{"local-address":"192.168.10.8","local-tcp-port":64100}}
        self.client = Mock()
        self.client.request.return_value = {"response-code":200,"user-token":"a"*32}
        door = SimpleNamespace(secure=False, address="DOOR001", kind="door", name="Example door", relay=1)
        self.client.configuration.return_value = SimpleNamespace(raw=self.device, targets=[door])
        self.ui = Mock()
        self.ui.consumeEnrollment.return_value = True
        self.jfs = self.enterContext(patch.object(lab, "_jfs", side_effect=self.api))
        self.remote = self.enterContext(patch.object(lab, "RemoteIconaClient", return_value=self.client))
        self.key = json.loads(lab.choices(self.auth))[0]["key"]

    def api(self, token, operation, body):
        self.assertEqual(token, "mock_session")
        if operation=="lst":
            return {"entries":[self.conn] if body["tag"]["value"]=="VIP_CONNECTION" else self.rows}
        if body["name"]=="test":
            return dict(self.conn,content=self.device)
        return dict(self.user,content={"activation-code":"synthetic-code"})

    def enroll(self):
        return json.loads(lab.enroll(self.auth, self.key, self.ui))

    def tearDown(self):
        self.client.open_target.assert_not_called()
        self.assertLessEqual(self.client.request.call_count,1)

    def test_inventory_read_only(self):
        results=lab.choices(self.auth)
        self.assertNotIn("synthetic-code",results)
        self.assertNotIn("mock_device",results)
        self.assertTrue(all(call.args[1]=="lst" for call in self.jfs.call_args_list))
        self.remote.assert_not_called()

    def test_success_and_restore(self):
        r=self.enroll()
        self.assertEqual(r["status"],"ok")
        self.assertTrue(self.remote.call_args.kwargs["relay_only"])
        self.assertTrue(self.remote.call_args.kwargs["enrollment"])
        self.assertNotIn("synthetic-code",str(r))
        self.assertNotIn("mock_session",str(r))
        self.assertEqual(lab.valid(lab.restore(self.auth,r["binding"]))["door"],"DOOR001")
        self.client.authenticate.assert_called_once_with("a"*32)
        self.client.close.assert_called_once()

    def test_stale_selection(self):
        self.user["metadata"]["user-activated"]=False
        self.assertEqual(self.enroll()["status"],"inventory")
        self.remote.assert_not_called()

    def test_wrong_monitor(self):
        self.device["viper-p2p"]["http"]["duuid"]="wrong"
        self.assertEqual(self.enroll()["status"],"inventory")
        self.remote.assert_not_called()

    def test_cancel_before_registration(self):
        self.ui.consumeEnrollment.return_value=False
        self.assertEqual(self.enroll()["status"],"cancelled")
        self.client.request.assert_not_called()
        self.client.close.assert_called_once()

    def test_no_retry_after_timeout(self):
        self.client.request.side_effect=TimeoutError("synthetic-code")
        self.assertEqual(self.enroll(),{"status":"uncertain"})

    def test_refused(self):
        self.client.request.return_value={"response-code":403}
        self.assertEqual(self.enroll(),{"status":"refused"})
        self.client.authenticate.assert_not_called()

    def test_duplicate_label(self):
        self.rows.append(dict(self.user,name="test_b"))
        self.assertFalse(any(c["unique"] for c in json.loads(lab.choices(self.auth))))
        self.assertEqual(self.enroll(),{"status":"inventory"})
        self.remote.assert_not_called()

    def test_different_owner(self):
        self.user["ownerAuthId"]="other"
        self.assertEqual(self.enroll()["status"],"inventory")
        self.remote.assert_not_called()

    def test_no_registration_with_expired_session(self):
        self.auth=json.dumps(dict(json.loads(self.auth),expires=0))
        self.assertEqual(self.enroll()["status"],"inventory")
        self.remote.assert_not_called()

    def test_ambiguous_door_is_not_bound(self):
        self.client.configuration.return_value.targets *= 2
        self.assertEqual(self.enroll(),{"status":"uncertain"})

    def test_activation_mode_separate(self):
        with patch.object(lab.p2p, "_post", return_value='{"result":"SUCCESS","data":{"sdp":"YQ=="}}') as post:
            for enrollment,mode in [(True,"user_cloud_token"),(False,"user_viper_token")]:
                lab.p2p.p2p_start("test","fake","dummy","a",enrollment=enrollment)
                self.assertEqual(json.loads(post.call_args.args[1])["data"]["authMode"],mode)
