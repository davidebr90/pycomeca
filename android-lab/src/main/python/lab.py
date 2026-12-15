"""Android interface for the in-tree client."""
import hashlib
import ipaddress
import json
import logging
import re
import secrets
import socket
import time

from pycomeca.client import IconaClient
from pycomeca.profile import Profile
from pycomeca.remote import p2p, stun
from pycomeca.remote.session import RemoteIconaClient, STUN_SERVER

# No library logs on Android. UI gets only the fixed messages below.
logging.getLogger("pycomeca").addHandler(logging.NullHandler())
logging.getLogger("pycomeca").propagate = False


def valid(data):
    p = json.loads(data)
    if not (p["v"] == 1 and time.time() < p["expires"] <= time.time()+86500
            and re.fullmatch(r"[a-zA-Z0-9._-]{1,160}", p["device"])
            and re.fullmatch(r"[0-9a-fA-F]{32}", p["vip"])
            and re.fullmatch(r"[!-~]{1,16384}", p["oauth"])
            and re.fullmatch(r"[a-zA-Z0-9]{6,16}", p["door"])
            and type(p["relay"]) is int and 1 <= p["relay"] <= 255):
        raise ValueError()
    addr = ipaddress.IPv4Address(p["host"])
    if not any(addr in ipaddress.ip_network(net) for net in
               ("10.0.0.0/8", "192.168.0.0/16", "172.16.0.0/12")):
        raise ValueError()
    return p


def _jfs(token, operation, body):
    if operation not in ("lst", "get"):
        raise ValueError()
    service = "jfs/" + operation
    if not re.fullmatch(r"[!-~]{1,16384}", token):
        raise ValueError()
    request_id = str(secrets.randbelow(10**9))
    payload = {"ccapi": {
        "version": "1.1.0", "login": {"bearer": token},
        "endpoint": {"requuid": request_id, "service": service, "version": "1.1.0"},
        "body": body,
    }}
    raw = p2p._post(p2p.BASE + "/servicerest/" + service, json.dumps(payload).encode(),
                    {"Content-Type": "application/json", "Authorization": "Bearer " + token}, 15)
    data = json.loads(raw)["ccapi"]
    endpoint = data["endpoint"]
    if (endpoint["service"] != service or endpoint["requuid"] != request_id
            or (data.get("error") is not None and data["error"]["code"] != 0)):
        raise ValueError()
    return data["body"]


def _filter(value, regex=False):
    return {"value": value, "regex": regex, "caseInsensitive": True}


def _monitor(token):
    entry, = _jfs(token, "lst", {"name": None, "tag": _filter("VIP_CONNECTION")})["entries"]
    if (entry["tag"].upper() != "VIP_CONNECTION" or entry["metadata"]["model-id"] != "MSVF"
            or not re.fullmatch(r"[a-zA-Z0-9._-]{1,160}", entry["ownerUuid"])):
        raise ValueError()
    return entry


def account(email, password):
    """Fresh OAuth and read-only inventory. An account login never grants ViP by itself."""
    if not email.strip() or not password:
        raise ValueError()
    token = p2p.oauth_login(email.strip(), password)
    return json.dumps({"device": _monitor(token)["ownerUuid"], "oauth": token,
                       "expires": int(time.time()) + 86400})


def _options(session):
    auth = json.loads(session)
    if not time.time() < auth["expires"] <= time.time()+86500:
        raise ValueError()
    token = auth["oauth"]
    device = _monitor(token)
    if (device["ownerUuid"] != auth["device"] or not device["name"]
            or not device["ownerAuthId"]):
        raise ValueError()
    rows = _jfs(token, "lst", {"name": _filter(device["name"], True),
                                "tag": _filter("VIP_ACTIVATION", True)})["entries"]
    choices = {}
    for row in rows:
        meta = row["metadata"]
        active = meta["user-activated"]
        if (row["tag"].upper() != "VIP_ACTIVATION" or type(active) is not bool
                or not row["name"] or any(row[k] != device[k] for k in ("ownerUuid","ownerAuthId"))):
            raise ValueError()
        identity = [row[k] for k in ("ownerUuid","ownerAuthId","name")]
        key = hashlib.sha256(json.dumps(identity+[active, meta], sort_keys=True).encode()).hexdigest()
        if key in choices or any(r["name"] == row["name"] for r in choices.values()):
            raise ValueError()
        choices[key] = row
    return auth, device, choices


def _labels(users):
    labels = []
    for key, row in users.items():
        meta = row["metadata"]
        name = meta.get("user-description") or ""
        if not isinstance(name, str):
            raise ValueError()
        name = "".join(c for c in name if c.isprintable()).strip()[:60]
        labels.append({"key": key, "name": name, "active": meta["user-activated"]})
    for label in labels:
        label["unique"] = bool(label["name"]) and sum(
            item["name"].casefold() == label["name"].casefold() for item in labels) == 1
    return labels


def choices(session):
    _, _, users = _options(session)
    return json.dumps(_labels(users))


def _document(token, row):
    doc = _jfs(token, "get", {k: row[k] for k in ("name","ownerAuthId")})
    if (any(doc[k] != row[k] for k in ("name","ownerAuthId","ownerUuid"))
            or doc["tag"].upper() != row["tag"].upper()):
        raise ValueError()
    return doc


def _prepare(session, key):
    auth, device, users = _options(session)
    row = users[key]
    if not any(item["unique"] and item["key"] == key for item in _labels(users)):
        raise ValueError()
    monitor = _document(auth["oauth"], device)["content"]
    server = monitor["viper-server"]
    host = server["local-address"]
    addr = ipaddress.IPv4Address(host)
    if (monitor["viper-p2p"]["http"]["duuid"] != auth["device"]
            or server["local-tcp-port"] != 64100
            or not any(addr in ipaddress.ip_network(net) for net in
                       ("10.0.0.0/8","172.16.0.0/12","192.168.0.0/16"))):
        raise ValueError()
    user = _document(auth["oauth"], row)
    if user["metadata"]["user-activated"] is not row["metadata"]["user-activated"]:
        raise ValueError()
    code = user["content"]["activation-code"]
    if not re.fullmatch(r"[!-~]{7,4096}", code):
        raise ValueError()
    return auth, host, code


def enroll(session, key, ui):
    """One explicit registration. No opening, replacement of other users or retries."""
    client = None
    attempted = False
    stage = "inventory"
    try:
        auth, host, code = _prepare(session, key)
        stage = "relay"
        client = RemoteIconaClient(Profile(host=host, timeout=55), auth["oauth"], auth["device"],
                                   code, secrets.token_hex(4), secrets.token_hex(12),
                                   relay_only=True, enrollment=True)
        client.connect()
        if auth["expires"] <= time.time() or not ui.consumeEnrollment():
            return json.dumps({"status":"cancelled"})
        attempted = True
        reply = client.request("UAUT", "user-cloud-activation", 1,
                               **{"cloud-activation-code": code, "description": "ViP Lab Android"})
        if reply.get("response-code") != 200 or reply.get("encryption-required", False) is not False:
            return json.dumps({"status":"refused"})
        vip = reply["user-token"]
        client.authenticate(vip)
        config = client.configuration()
        door, = [t for t in config.targets if t.kind == "door"]
        profile = json.dumps(dict(auth, v=1, vip=vip, host=host, door=door.address,
                                  relay=door.relay, probe=""))
        confirmed_target(config, valid(profile))
        return json.dumps({"status":"ok", "binding":link(session, profile)})
    except Exception:
        return json.dumps({"status":"uncertain" if attempted else stage})
    finally:
        if client:
            try:
                client.close()
            except Exception:
                pass


def link(session, imported):
    """Check a live import. Persist only the monitor binding, never OAuth or PHP."""
    p = valid(imported)
    binding = json.dumps({k: p[k] for k in ("v", "device", "vip", "door", "relay", "host")})
    restore(session, binding)
    return binding


def restore(session, binding):
    auth = json.loads(session)
    p = json.loads(binding)
    if auth["device"] != p["device"] or set(p) != {"v", "device", "vip", "door", "relay", "host"}:
        raise ValueError()
    p.update(oauth=auth["oauth"], expires=auth["expires"], probe="")
    result = json.dumps(p)
    valid(result)
    return result


def binding():
    addr = socket.gethostbyname(STUN_SERVER[0])
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
        sock.settimeout(5)
        sock.connect((addr, STUN_SERVER[1]))
        req = stun.Message(stun.BINDING_REQUEST, stun.new_transaction_id())
        sock.send(req.encode())
        reply = stun.Message.decode(sock.recv(2048))
        value = reply.get(stun.ATTR_XOR_MAPPED_ADDRESS)
        if (reply.transaction_id != req.transaction_id or reply.message_type != stun.BINDING_SUCCESS
                or not value or not stun.xor_mapped_address(value, req.transaction_id)[1]):
            raise ValueError()
    return True


def confirmed_target(config, p):
    door, = [t for t in config.targets if t.kind == "door"]
    if (config.raw["viper-p2p"]["http"]["duuid"] != p["device"]
            or door.secure or door.address != p["door"] or door.relay != p["relay"]
            or not door.name.strip() or len(door.name) > 80 or not door.name.isprintable()):
        raise ValueError()
    return door


def execute(mode, profile, ui):
    # One worker, one transport, one session. Only an attended relay test may actuate.
    stage = "Profilo"
    client = None
    attempted = False
    started = time.monotonic()
    def report(message):
        ui.note(message, int((time.monotonic() - started)*1000))
    try:
        if mode not in ("lan", "relay", "open"):
            raise ValueError()
        p = valid(profile)
        route = Profile(host=p["host"], timeout=55 if mode != "lan" else 10)
        stage = "Connessione locale" if mode == "lan" else "Sessione relay"
        if mode == "lan":
            client = IconaClient(route)
        else:
            client = RemoteIconaClient(route, p["oauth"], p["device"], p["vip"],
                                       secrets.token_hex(4), secrets.token_hex(12), relay_only=True)
        client.connect()
        report("TCP locale collegato" if mode == "lan" else "Relay UDP · ICE e PseudoTCP attivi")
        stage = "Autenticazione ViP"
        client.authenticate(p["vip"])
        report("UAUT · accesso riuscito")
        stage = "Rubrica"
        config = client.configuration()
        report("UCFG · rubrica ricevuta")
        stage = "Identità della porta"
        target = confirmed_target(config, p)
        if mode == "relay":
            ui.verifiedDoor(target.name.strip())
        report("Monitor e porta verificati")
        if mode != "open":
            return "read"
        if not ui.consumeConsent() or time.monotonic()-started > 45:
            return "cancelled"
        attempted = True
        outcome = client.open_target(config, target)
        return "event" if outcome.get("status") == "opened_confirmed" else "uncertain"
    except Exception as exc:
        if attempted:
            return "uncertain"
        failure = ("timeout" if isinstance(exc, TimeoutError) else
                   "segnalazione cloud rifiutata" if isinstance(exc, p2p.SignalingError)
                   else "rete non disponibile" if isinstance(exc, OSError) else "verifica fallita")
        report(stage + " · " + failure)
        return "error"
    finally:
        if client:
            try:
                client.close()
            except Exception:
                pass
