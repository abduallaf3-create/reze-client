"""Microsoft sign-in with a code (device code flow): Reze shows a short code, the
player enters it at microsoft.com/link, and Reze finishes signing in by itself.
The password never passes through Reze.

Needs an Azure app ID (Settings) with "Allow public client flows" turned on and
Minecraft API access approved by Mojang."""
import threading
import time

import minecraft_launcher_lib as mll
import requests

from . import core

AUTH = "https://login.microsoftonline.com/consumers/oauth2/v2.0"
SCOPE = "XboxLive.signin offline_access"

_lock = threading.Lock()
_state = {"phase": "idle"}  # idle | waiting | done | error


def status():
    with _lock:
        return dict(_state)


def _set(**kw):
    with _lock:
        _state.clear()
        _state.update(kw)


def _minecraft_account(ms_token, refresh_token, client_id):
    xbl = mll.microsoft_account.authenticate_with_xbl(ms_token)
    uhs = xbl["DisplayClaims"]["xui"][0]["uhs"]
    xsts = mll.microsoft_account.authenticate_with_xsts(xbl["Token"])
    if "Token" not in xsts:
        code = xsts.get("XErr")
        reasons = {2148916233: "This Microsoft account has no Xbox profile yet. Sign in once at minecraft.net, then try again.",
                   2148916238: "This is a child account. An adult needs to add it to a Microsoft family first."}
        raise ValueError(reasons.get(code, "Xbox sign-in was refused."))
    mc = mll.microsoft_account.authenticate_with_minecraft(uhs, xsts["Token"])
    if "access_token" not in mc:
        raise ValueError("Minecraft refused this sign-in app. The Azure app needs Minecraft access approved by Mojang.")
    profile = mll.microsoft_account.get_profile(mc["access_token"])
    if "error" in profile or "name" not in profile:
        raise ValueError("This Microsoft account doesn't own Minecraft: Java Edition.")
    return {"type": "microsoft", "name": profile["name"], "id": profile["id"],
            "access_token": mc["access_token"], "refresh_token": refresh_token,
            "client_id": client_id, "flow": "device", "saved": time.time()}


def _poll(client_id, device_code, interval, expires):
    deadline = time.time() + expires
    while time.time() < deadline:
        time.sleep(interval)
        with _lock:
            if _state.get("phase") != "waiting":
                return  # cancelled
        r = requests.post(f"{AUTH}/token", data={
            "grant_type": "urn:ietf:params:oauth:grant-type:device_code",
            "client_id": client_id, "device_code": device_code}, timeout=20)
        data = r.json()
        err = data.get("error")
        if err == "authorization_pending":
            continue
        if err == "slow_down":
            interval += 5
            continue
        if err:
            msg = {"authorization_declined": "Sign-in was declined.",
                   "expired_token": "The code ran out. Start again."}.get(err, data.get("error_description", err).split("\r\n")[0])
            _set(phase="error", error=msg)
            return
        try:
            _set(phase="finishing")
            acc = _minecraft_account(data["access_token"], data.get("refresh_token"), client_id)
            core.save_account(acc)
            _set(phase="done", name=acc["name"])
        except Exception as e:
            _set(phase="error", error=str(e) or "Sign-in failed.")
        return
    _set(phase="error", error="The code ran out. Start again.")


def start():
    cid = core.load_settings()["ms_client_id"].strip()
    if not cid:
        raise ValueError("Microsoft sign-in needs your Azure app ID. Add it under Settings, Microsoft sign-in app.")
    r = requests.post(f"{AUTH}/devicecode", data={"client_id": cid, "scope": SCOPE}, timeout=20)
    data = r.json()
    if "user_code" not in data:
        desc = (data.get("error_description") or data.get("error") or "unknown error").split("\r\n")[0]
        if "AADSTS7000218" in desc or "client_assertion" in desc:
            desc = "Turn on \"Allow public client flows\" in your Azure app's Authentication page."
        raise ValueError("Microsoft didn't give a code: " + desc)
    _set(phase="waiting", code=data["user_code"], url=data.get("verification_uri", "https://www.microsoft.com/link"),
         expires=time.time() + int(data.get("expires_in", 900)))
    threading.Thread(target=_poll, args=(cid, data["device_code"], int(data.get("interval", 5)),
                                         int(data.get("expires_in", 900))), daemon=True).start()
    return status()


def cancel():
    _set(phase="idle")


def refresh(acc):
    """New Minecraft token from the saved refresh token (device-flow accounts)."""
    r = requests.post(f"{AUTH}/token", data={"grant_type": "refresh_token", "client_id": acc["client_id"],
                                             "refresh_token": acc["refresh_token"], "scope": SCOPE}, timeout=20)
    data = r.json()
    if "access_token" not in data:
        raise ValueError("Your Microsoft sign-in ran out. Sign in again in Settings.")
    new = _minecraft_account(data["access_token"], data.get("refresh_token", acc["refresh_token"]), acc["client_id"])
    core.save_account(new)
    return new
