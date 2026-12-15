import importlib.util
import json
from pathlib import Path
import time
from types import SimpleNamespace
import unittest
from unittest.mock import Mock, patch

from pycomeca.remote import ice

path = Path(__file__).resolve().parents[1] / "android-lab/src/main/python/lab.py"
spec = importlib.util.spec_from_file_location("vip_lab", path)
lab = importlib.util.module_from_spec(spec)
spec.loader.exec_module(lab)


class MobileLabTests(unittest.TestCase):
    def setUp(self):
        self.p = dict(v=1, expires=int(time.time())+600, vip="a"*32, oauth="mock_oauth",
                      device="mock_device", door="DOOR001", relay=1, host="192.168.10.1")
        self.ui = Mock()
        self.ui.consumeConsent.return_value = True
        self.door = SimpleNamespace(secure=False, address="DOOR001", kind="door",
                                    name="Example door", relay=1)
        self.client = Mock()
        self.cfg = SimpleNamespace(raw={"viper-p2p":{"http":{"duuid":"mock_device"}}},
                                   targets=[self.door])
        self.client.configuration.return_value = self.cfg
        self.client.open_target.return_value = {"status":"opened_confirmed"}

    def execute(self, mode):
        with patch.object(lab, "RemoteIconaClient", return_value=self.client) as remote, \
             patch.object(lab, "IconaClient", return_value=self.client) as local:
            outcome = lab.execute(mode, json.dumps(self.p), self.ui)
            if remote.called:
                self.assertTrue(remote.call_args.kwargs["relay_only"])
                local.assert_not_called()
            self.assertNotIn("mock_", str(self.ui.note.call_args_list))
            return outcome

    def test_reads_cannot_open(self):
        for mode in ("lan","relay"):
            self.assertEqual(self.execute(mode), "read")
        self.client.open_target.assert_not_called()
        self.ui.consumeConsent.assert_not_called()

    def test_account_inventory_is_bound_to_login(self):
        entry = {"metadata":{"model-id":"MSVF"}, "ownerUuid":"mock_device", "tag":"vip_connection"}
        response = {"ccapi":{"body":{"entries":[entry]},
                             "endpoint":{"service":"jfs/lst","requuid":"42"}}}
        with patch.object(lab.p2p, "oauth_login", return_value="new_oauth") as login, \
             patch.object(lab.secrets, "randbelow", return_value=42), \
             patch.object(lab.p2p, "_post", return_value=json.dumps(response)) as post:
            auth = json.loads(lab.account(" test@example.invalid ", "fake pass "))
            login.assert_called_once_with("test@example.invalid", "fake pass ")
            self.assertEqual(auth["device"], "mock_device")
            self.assertNotIn("fake pass", str(post.call_args))
            self.assertEqual(set(auth), {"device", "expires", "oauth"})
            for entries in ([], [entry, entry], [dict(entry, tag="wrong")],
                            [dict(entry, metadata={"model-id":"other"})]):
                response["ccapi"]["body"]["entries"]=entries
                post.return_value=json.dumps(response)
                with self.assertRaises(ValueError):
                    lab.account("test@example.invalid", "fake")
            response["ccapi"]["body"]["entries"]=[entry]
            response["ccapi"]["endpoint"]["requuid"]="wrong"
            post.return_value=json.dumps(response)
            with self.assertRaises(ValueError):
                lab.account("test@example.invalid", "fake")

    def test_account_pairing_keeps_only_installation(self):
        session=json.dumps(dict(device="mock_device",oauth="fresh",expires=int(time.time())+500))
        imported=json.dumps(dict(self.p,probe="mock_php"))
        binding=lab.link(session,imported)
        self.assertEqual(set(json.loads(binding)),{"device","door","relay","host","v","vip"})
        active=lab.valid(lab.restore(session,binding))
        self.assertEqual(active["oauth"],"fresh")
        self.assertEqual(active["probe"],"")
        other=json.dumps(dict(json.loads(session),device="other"))
        for action,args in [(lab.link,(other,imported)),(lab.restore,(other,binding)),
                            (lab.link,(session,json.dumps(dict(self.p,expires=0)))),
                            (lab.restore,(session,imported))]:
            with self.assertRaises(ValueError):
                action(*args)

    def test_invalid_profiles_stop_before_network(self):
        for change in (dict(expires=0),dict(host="127.0.0.1"),dict(host="8.8.8.8"),
                       dict(vip="bad"),dict(door=""),dict(oauth="bad\nheader")):
            with self.subTest(field=next(iter(change))):
                with patch.dict(self.p,change):
                    self.assertEqual(self.execute("open"),"error")
        self.client.connect.assert_not_called()

    def test_mismatch_and_absent_consent(self):
        self.ui.consumeConsent.return_value=False
        self.assertEqual(self.execute("open"),"cancelled")
        self.ui.consumeConsent.return_value=True
        for changes in (dict(device="other"),dict(door="OTHER123"),dict(relay=2)):
            with patch.dict(self.p,changes):
                self.assertEqual(self.execute("open"),"error")
        self.door.secure=True
        self.assertEqual(self.execute("open"),"error")
        self.door.secure=False
        self.cfg.targets.append(self.door)
        self.assertEqual(self.execute("open"),"error")
        self.client.open_target.assert_not_called()

    def test_single_invocation(self):
        self.assertEqual(self.execute("open"),"event")
        self.client.open_target.assert_called_once_with(self.cfg,self.door)
        self.client.close.assert_called_once()

    def test_timeout_does_not_repeat_or_print_secrets(self):
        self.client.open_target.side_effect=TimeoutError("mock_secret")
        self.assertEqual(self.execute("open"),"uncertain")
        self.client.open_target.assert_called_once()
        self.client.close.assert_called_once()

    def test_ice_data_is_pinned_to_selected_peer(self):
        agent=Mock(selected=("192.0.2.1",1234))
        stream=ice.IceStream(agent)
        agent.sock.recvfrom.side_effect=[(b"data",("192.0.2.2",1234)),(b"data",agent.selected)]
        self.assertIsNone(stream.recv(1))
        self.assertEqual(stream.recv(1),b"data")
