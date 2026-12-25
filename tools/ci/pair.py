#!/usr/bin/env python3
"""Two emulators share one game over real sockets: A hosts, B joins by address and code, then by the link and from Home.
At the end A dies, B hosts in its place, and A comes back and joins B.

pair.py APK

Needs what the emulator action gives its script: emulator-5554 booted, $ANDROID_HOME, avdmanager on PATH and the system
image. Creates and boots emulator-5556 itself and shuts it down again. B reaches the runner as
10.0.2.2, and `adb forward` takes the port on to A; a second one leads to B. They see each other's announcement, but
whether the address in it leads anywhere is not known, so A gets B's address after the takeover by the link.

The steps build on each other, so the first that fails ends the run. $SMOKE_OUT (default build/pair) gets NN-step-A.png
and NN-step-B.png with their texts beside them, logcat-A.txt, logcat-B.txt, emulator-B.log and report.md. Exit 1 when a
step failed or the app crashed on either.
"""

import os
import re
import signal
import subprocess
import sys
import time
import traceback
from contextlib import contextmanager
from pathlib import Path

from device import PACKAGE, Device, Missing, adb

OUT = Path(os.environ.get("SMOKE_OUT", "build/pair"))
PORT = 47800  # the app's, on the host
ADDRESS = f"10.0.2.2:{PORT}"  # the runner's loopback, as an emulator sees it
PORT_B = 47801  # the runner's, for the app's port on B
ADDRESS_B = f"10.0.2.2:{PORT_B}"
SERIAL_A, SERIAL_B = "emulator-5554", "emulator-5556"
AVD_B = "pair-b"
IMAGE = "system-images;android-36;google_apis;x86_64"  # as the action boots A
BOOT_SECONDS = 420
RUN_SECONDS = 25 * 60  # all of it, so that there is still a report when the job's own limit is near
SEEN_SECONDS = 60  # for a change to reach the other device
SERVICE = "SharedGameService"  # keeps a shared game running while the app is out of sight
POCKET_SECONDS = 20  # longer than either side waits before it takes a silent device for gone

CODE = re.compile(r"[A-Z0-9]{4}-[A-Z0-9]{4}")
PHASE = re.compile(r"Round \d+, \w+ phase")
WHO_PLAYS = re.compile(r"Who plays on this (phone|tablet)\?")
CUT_OFF = re.compile(r".*It connects again by itself\..*", re.S)
UNDO = re.compile(r"Undo(: .*)?")
# The strategy cards of a three-player game, two each, in the order picked: turns then go 1, 2, 3.
CARDS = ["1 Leadership", "2 Diplomacy", "3 Politics", "4 Construction", "5 Trade", "6 Warfare"]


class TooLong(BaseException):
    """Not an Exception, so that nothing that carries on after a failure swallows it."""


class Side(Device):
    """One of the two, which every complaint names."""

    def __init__(self, name, serial, report):
        self.name = name
        super().__init__(OUT, serial=serial, tag=f"pair {name}", report=report)

    def say(self, line):
        super().say(f"{self.name}: {line}")

    def shot(self, name, look=True):
        super().shot(f"{name}-{self.name}", look)

    def look(self):
        try:
            return super().look()
        except RuntimeError as error:
            raise RuntimeError(f"device {self.name}: {error}") from error

    def find(self, wanted, seconds=6, main=False):
        try:
            return super().find(wanted, seconds, main)
        except Missing as error:
            raise Missing(f"device {self.name}: {error}") from error

    def shows(self, wanted):
        """Whether the screen as last looked at says all of WANTED."""
        return all(self.on_screen(w) for w in wanted)

    def kill(self):
        """As Android ends an app: no goodbye, and nothing but its files is left."""
        self.adb("shell", "am", "force-stop", PACKAGE)

    def in_game(self):
        return bool(self.on_screen(PHASE) or (self.on_screen("Tools") and self.on_screen("Players")))


# --- the second emulator


def boot(process):
    deadline = time.monotonic() + BOOT_SECONDS
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"emulator B ended with {process.returncode}; see emulator-B.log")
        try:
            if adb("shell", "getprop", "sys.boot_completed", serial=SERIAL_B, check=False).strip() == "1":
                return
        except subprocess.TimeoutExpired:
            pass
        time.sleep(3)
    raise RuntimeError(f"emulator B did not boot within {BOOT_SECONDS} s; see emulator-B.log")


@contextmanager
def second_emulator():
    create = ["avdmanager", "create", "avd", "--force", "--name", AVD_B, "--package", IMAGE, "--device", "pixel_6"]
    # "no" to the question about a hardware profile of one's own.
    subprocess.run(create, input=b"no\n", check=True, timeout=180)
    command = [
        str(Path(os.environ["ANDROID_HOME"]) / "emulator" / "emulator"), "-avd", AVD_B,
        "-port", SERIAL_B.split("-")[1], "-no-window", "-gpu", "swiftshader_indirect", "-no-snapshot", "-no-audio",
        "-no-boot-anim", "-camera-back", "none", "-no-metrics", "-memory", "2048", "-cores", "2",
    ]
    with open(OUT / "emulator-B.log", "wb") as log:
        began = time.monotonic()
        process = subprocess.Popen(command, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            boot(process)
            print(f"pair: emulator B booted in {time.monotonic() - began:.0f} s", flush=True)
            # What the action does for A.
            for scale in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
                adb("shell", "settings", "put", "global", scale, "0.0", serial=SERIAL_B)
            yield
        finally:
            shut_down(process)


def shut_down(process):
    signal.alarm(0)
    try:
        adb("emu", "kill", serial=SERIAL_B, check=False)
        process.wait(60)
    except subprocess.TimeoutExpired:
        os.killpg(process.pid, signal.SIGKILL)
        process.wait(30)


def prepare(serial, apk):
    adb("logcat", "-G", "16M", serial=serial)
    # A slow runner makes System UI "not respond"; that dialog would cover the app.
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1", serial=serial)
    # One waits, sometimes for minutes, while the other is driven.
    adb("shell", "svc", "power", "stayon", "true", serial=serial)
    adb("shell", "input", "keyevent", "82", serial=serial)
    adb("install", apk, serial=serial)
    # Asked when a seat is claimed; granted beforehand, so that Android's dialog does not stand in the way.
    adb("shell", "pm", "grant", PACKAGE, "android.permission.POST_NOTIFICATIONS", serial=serial)


# --- the steps


class Pair:
    def __init__(self, report):
        self.report = report
        self.a = Side("A", SERIAL_A, report)
        self.b = Side("B", SERIAL_B, report)
        self.sides = (self.a, self.b)
        self.steps = 0
        self.code = None
        self.answered = False

    def say(self, line):
        print(f"pair: {line}", flush=True)
        self.report.append(line)

    def capture(self, name):
        self.steps += 1
        for side in self.sides:
            try:
                side.look()
                side.capture(OUT / f"{self.steps:02d}-{name}-{side.name}")
            except Exception as error:  # noqa: BLE001 - the other device's picture is still worth having
                self.say(f"no picture of device {side.name}: {error}")

    def step(self, name, act):
        began = time.monotonic()
        slug = re.sub(r"\W+", "-", name).strip("-")
        try:
            act()
            for side in self.sides:
                if side.crashes():
                    raise RuntimeError(f"device {side.name}: the app crashed; see logcat-{side.name}.txt")
        except (Exception, TooLong) as error:
            self.say(f"FAILED: {name}: {error}")
            self.capture(f"failed-{slug}")
            for side in self.sides:
                self.say(f"On the screen of device {side.name}: {' | '.join(side.texts())}")
            raise
        self.say(f"ok: {name} ({time.monotonic() - began:.0f} s)")
        self.capture(slug)

    def watch(self, target, wanted, began, meanwhile):
        """Looks at TARGET until it says all of WANTED, and returns how long after BEGAN that was. MEANWHILE is called
        with the seconds gone after every look that did not show it; True from it starts the time again."""
        lower = 0.0
        while True:
            asked = time.monotonic() - began
            target.look()
            if target.shows(wanted):
                break
            lower = asked
            if asked > SEEN_SECONDS:
                raise Missing(
                    f"device {target.name} does not show {wanted} after {SEEN_SECONDS} s; "
                    f"on screen: {' | '.join(target.texts())}"
                )
            if meanwhile(asked):
                began, lower = time.monotonic(), 0.0
        return f"between {lower:.1f} and {time.monotonic() - began:.1f} s"

    def change(self, what, source, label, target, wanted):
        """Taps LABEL on SOURCE; TARGET has to show WANTED, and then SOURCE too."""
        target.look()
        if target.shows(wanted):
            raise Missing(f"device {target.name} shows {wanted} already, before {what}")
        node = source.bring_in(label, source.find(label, 15))
        began = time.monotonic()
        source.press(node)

        def advice(asked):
            # An advice sheet on the device that was tapped holds the act back until it is answered.
            if asked < 5:
                return False
            source.look()
            return source.answer_advice()

        took = self.watch(target, wanted, began, advice)
        self.say(f"Time: {what}: on device {target.name} {took} after the tap")
        for text in wanted:
            if not source.wait(text, 15):
                raise Missing(f"device {source.name} does not show {text!r} itself; on screen: {source.texts()}")

    def start_game(self):
        a = self.a
        a.start()
        a.wait("New game", 90)
        a.tap("New game")
        a.tap("3 players")
        a.tap("Start")
        if not a.wait("Round 1, Strategy phase", 30):
            raise Missing(f"device A: the game did not start; on screen: {a.texts()}")

    def share(self):
        a = self.a
        a.tool("Several devices")
        a.tap("Share this game", 15)
        node = a.find(CODE, 60)
        self.code = next(t for t in (node.text, node.description) if CODE.fullmatch(t))
        self.say(f"The code is {self.code}")
        self.capture("code")
        a.to("Now")

    def fill(self, label, value):
        b = self.b
        b.bring_in(label, b.find(label, 15))
        # The field itself, where a word beside it says the same.
        node = next((n for n in b.nodes if n.description == label), None) or b.on_screen(label)
        b.press(node)
        time.sleep(0.6)
        b.key("KEYCODE_MOVE_END")
        b.adb("shell", "input", "keyevent", *["KEYCODE_DEL"] * 40)
        b.write(value)
        b.hide_keyboard()

    def ask_to_join(self, code):
        """Fills the form, taps Join and returns when that was."""
        self.fill("Address", ADDRESS)
        self.fill("Code", code)
        self.b.find("Join")
        # Of several that say it, the button is the lowest.
        button = max((n for n in self.b.nodes if n.says("Join")), key=lambda n: n.box[1])
        began = time.monotonic()
        self.b.press(button)
        return began

    def wrong_code(self):
        b = self.b
        b.start()
        b.wait("New game", 90)
        b.tap("Join a game")
        # Of the code's own letters, so that it is one the form takes.
        letters = self.code.replace("-", "")
        other = next((c for c in letters if c != letters[0]), "A" if letters[0] != "A" else "B")
        wrong = other + self.code[1:]
        began = self.ask_to_join(wrong)
        while time.monotonic() - began < 20:
            b.look()
            if b.in_game():
                raise RuntimeError(f"device B joined with the wrong code {wrong}; on screen: {' | '.join(b.texts())}")
        self.say(f"Device B did not join with {wrong}; it says: {' | '.join(b.texts())}")

    def join(self):
        a, b = self.a, self.b
        if not b.sees("Join"):
            for _ in range(5):
                if b.at_home():
                    break
                b.key("KEYCODE_BACK")
                b.look()
            b.tap("Join a game")
        a.look()
        phase, undo = a.on_screen(PHASE), a.on_screen(UNDO)
        if not phase or not undo:
            raise Missing(f"device A does not show its game; on screen: {' | '.join(a.texts())}")
        same = [phase.description or phase.text, undo.text or undo.description]
        began = self.ask_to_join(self.code)

        def to_now(_asked):
            self.say_who_plays()
            # A game that opens elsewhere than on Now.
            if b.in_game() and not b.on_screen(PHASE):
                b.to("Now")
            return False

        took = self.watch(b, same, began, to_now)
        self.say(f"Time: joining: device B shows the game {took} after the tap")
        if not self.answered:
            b.wait(WHO_PLAYS, 15)
            self.say_who_plays()
        a.look()
        # On Now a name stands inside a sentence.
        players = [set(re.findall(r"\bPlayer \d\b", " | ".join(side.texts()))) for side in self.sides]
        if not players[0] or players[0] != players[1]:
            raise Missing(f"other players: device A {sorted(players[0])}, device B {sorted(players[1])}")
        for side, here, there in ((a, a.texts(), b.texts()), (b, b.texts(), a.texts())):
            self.say(f"Only on device {side.name}: {' | '.join(t for t in here if t not in there) or 'nothing'}")

    def say_who_plays(self):
        """Answers the question that B asks once after joining, if it is on the screen as last looked at."""
        b = self.b
        if b.on_screen(WHO_PLAYS):
            b.tap("Player 2")
            b.tap("Done")
            self.answered = True
            b.look()

    def claimed(self):
        if not self.answered:
            raise Missing("device B did not ask who plays on it")
        a = self.a
        # Nobody touched A while B joined, so it may have dimmed. The first touch then only wakes it.
        a.tap("Now")
        a.tool("Several devices")
        a.find("Player 2, on another device")
        self.capture("claimed")
        a.to("Now")

    def action_phase(self):
        for card in CARDS:
            self.a.tap(card, 15)
        wanted = ["Round 1, Action phase", "Next: Player 2"]
        self.change("the start of the action phase on A", self.a, "Start action phase", self.b, wanted)

    def end_turn_on_a(self):
        wanted = ["Next: Player 3", "Undo: Player 1 ended turn"]
        self.change("End turn on A", self.a, "End turn", self.b, wanted)

    def end_turn_on_b(self):
        wanted = ["Next: Player 1", "Undo: Player 2 ended turn"]
        self.change("End turn on B", self.b, "End turn", self.a, wanted)

    def undo_on_b(self):
        wanted = ["Next: Player 3", "Undo: Player 1 ended turn"]
        self.change("Undo on B", self.b, "Undo: Player 2 ended turn", self.a, wanted)

    def battle(self):
        """A begins one, B finds it on Now, and each rolls for a side. It is left open for the steps that follow."""
        a, b = self.a, self.b
        a.tool("Combat")
        for side in ("Attacker", "Defender"):
            a.tap(f"More: {side} Cruiser", 15)
        a.tap("Start the battle", 30)
        if not b.wait("Battle", 30):
            raise Missing(f"device B does not show the way to the battle; on screen: {' | '.join(b.texts())}")
        self.capture("battle-begun")
        b.tap("Battle")
        self.change("a roll on B", b, "Player 2 rolls 1 die", a, ["Defender rolls 1 die"])
        a.tap("Defender rolls 1 die", 15)
        # What it leads to is for the dice to say, but B can no longer roll for the defender in this round.
        deadline = time.monotonic() + SEEN_SECONDS
        while b.sees("Defender rolls 1 die"):
            if time.monotonic() > deadline:
                raise Missing(f"device B does not show the roll of A; on screen: {' | '.join(b.texts())}")
        a.to("Now")
        b.to("Now")

    def restart_b(self):
        a, b = self.a, self.b
        b.kill()
        wanted = ["Next: Player 1", "Undo: Player 2 ended turn"]
        a.tap("End turn", 15)
        for text in wanted:
            if not a.wait(text, 15):
                raise Missing(f"device A does not show {text!r} itself; on screen: {a.texts()}")
        began = time.monotonic()
        b.start()
        took = self.watch(b, wanted, began, lambda _asked: False)
        self.say(f"Time: B restarts: it shows what it missed {took} after its start")

    def end_turn_on_b_again(self):
        wanted = ["Next: Player 2", "Undo: Player 3 ended turn"]
        # Player 3 does not play on B, which can end the turn all the same.
        self.change("End turn on B after its restart", self.b, "End Player 3's turn", self.a, wanted)

    def restart_a(self):
        a, b = self.a, self.b
        a.kill()
        if not b.wait(CUT_OFF, 30):
            raise Missing(f"device B does not say that it is cut off; on screen: {' | '.join(b.texts())}")
        self.capture("cut-off")
        a.start()
        if not a.wait("Next: Player 2", 30):
            raise Missing(f"device A does not show its game again; on screen: {' | '.join(a.texts())}")
        wanted = ["Next: Player 3", "Undo: Player 1 ended turn"]
        self.change("End turn on A after its restart", a, "End turn", b, wanted)
        if b.on_screen(CUT_OFF):
            raise Missing(f"device B still says that it is cut off; on screen: {' | '.join(b.texts())}")

    def end_turn_on_b_at_last(self):
        wanted = ["Next: Player 1", "Undo: Player 2 ended turn"]
        self.change("End turn on B after the restart of A", self.b, "End turn", self.a, wanted)

    def join_by_link(self):
        """What the camera does with A's QR code. B has joined this game already, so it is only shown."""
        b = self.b
        link = f"orrery://join/1/{self.code.replace('-', '')}/{ADDRESS}"
        b.adb("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", link, PACKAGE)
        if not b.wait(PHASE, 30):
            raise Missing(f"device B does not show the game after the link; on screen: {b.texts()}")
        wanted = ["Next: Player 2", "Undo: Player 3 ended turn"]
        self.change("End turn on A after the link", self.a, "End turn", b, wanted)

    def pocket_b(self):
        a, b = self.a, self.b
        b.key("KEYCODE_HOME")
        time.sleep(POCKET_SECONDS)
        services = b.adb("shell", "dumpsys", "activity", "services", PACKAGE)
        if SERVICE not in services or "isForeground=true" not in services:
            raise Missing(f"device B runs no foreground {SERVICE}: {services}")
        wanted = ["Next: Player 3", "Undo: Player 1 ended turn"]
        a.tap("End turn", 15)
        for text in wanted:
            if not a.wait(text, 15):
                raise Missing(f"device A does not show {text!r} itself; on screen: {a.texts()}")
        call = "Player 2: your turn"  # B plays Player 2
        deadline = time.monotonic() + 15
        while call not in b.adb("shell", "dumpsys", "notification", "--noredact"):
            if time.monotonic() > deadline:
                raise Missing(f"device B has no notification {call!r}")
            time.sleep(1)
        began = time.monotonic()
        b.start()
        b.look()
        # At once: what it shows at the first look came in while it was away.
        if not b.shows(wanted) or b.on_screen(CUT_OFF):
            raise Missing(f"device B does not show {wanted} on its return; on screen: {' | '.join(b.texts())}")
        self.say(f"Time: B comes back: it shows the turn {time.monotonic() - began:.1f} s after its return")

    def take_over(self):
        """A is gone, and somebody says so on B."""
        a, b = self.a, self.b
        a.kill()
        if not b.wait(CUT_OFF, 30):
            raise Missing(f"device B does not say that it is cut off; on screen: {' | '.join(b.texts())}")
        # Offered once A has been gone for half a minute.
        b.tap("Host from here", 60)
        # The same words on the button of the question, over the game.
        b.find("Host the game from here?", 15)
        self.capture("take-over")
        b.tap("Host from here", 15)
        # A slow runner may take the minute from which on the time is asked about.
        if b.wait("Leave it out", 5):
            b.tap("Leave it out")
        wanted = ["Next: Player 1", "Undo: Player 2 ended turn"]
        b.tap("End turn", 15)  # B plays Player 2
        for text in wanted:
            if not b.wait(text, 15):
                raise Missing(f"device B does not show {text!r} as the host; on screen: {b.texts()}")

    def old_host_follows(self):
        """A still takes itself for the host. It has B's code, and joining tells it that B has taken over."""
        a, b = self.a, self.b
        a.start()
        if not a.wait(PHASE, 30):
            raise Missing(f"device A does not show its game again; on screen: {' | '.join(a.texts())}")
        link = f"orrery://join/1/{self.code.replace('-', '')}/{ADDRESS_B}"
        a.adb("shell", "am", "start", "-W", "-a", "android.intent.action.VIEW", "-d", link, PACKAGE)
        # Not asked when A has found B on the network by then: it follows B already, and the link only shows the game.
        if a.wait("Join the game", 10):
            a.tap("Join the game")
        # It is asked once who plays on it: nobody, as on the shared table.
        if a.wait(WHO_PLAYS, 15):
            a.tap("Nobody")
        for text in ("Next: Player 1", "Undo: Player 2 ended turn"):
            if not a.wait(text, 30):
                raise Missing(f"device A does not show {text!r}, tapped on B while it was away; on screen: {a.texts()}")
        wanted = ["Next: Player 2", "Undo: Player 3 ended turn"]
        self.change("End turn on A, which follows B now", a, "End turn", b, wanted)

    def run(self):
        for name, act in (
            ("A starts a game", self.start_game),
            ("A shares the game", self.share),
            ("B is refused with a wrong code", self.wrong_code),
            ("B joins", self.join),
            ("A shows who plays on B", self.claimed),
            ("A starts the action phase", self.action_phase),
            ("End turn on A", self.end_turn_on_a),
            ("End turn on B", self.end_turn_on_b),
            ("Undo on B", self.undo_on_b),
            ("A battle begun on A is fought on both", self.battle),
            ("B restarts and catches up by itself", self.restart_b),
            ("End turn on B after its restart", self.end_turn_on_b_again),
            ("A restarts and hosts again", self.restart_a),
            ("End turn on B after the restart of A", self.end_turn_on_b_at_last),
            ("B joins again by the link", self.join_by_link),
            ("B stays in the game from a pocket", self.pocket_b),
            ("A is gone and B hosts from here", self.take_over),
            ("A comes back and follows B", self.old_host_follows),
        ):
            self.step(name, act)


def keep(report, pair):
    """The report, both logs and the count of crashes, which is returned."""
    crashes = 0
    for name, serial in (("A", SERIAL_A), ("B", SERIAL_B)):
        try:
            (OUT / f"logcat-{name}.txt").write_text(adb("logcat", "-b", "all", "-d", serial=serial, check=False))
            side = next((s for s in pair.sides if s.name == name), None) if pair else None
            crashed = side.crashes() if side else 0
            crashes += crashed
            report.append(f"Device {name}: {crashed} crashes")
        except Exception as error:  # noqa: BLE001 - the other device's log is still worth having
            report.append(f"No log of device {name}: {error}")
    text = "".join(f"- {line}\n" for line in report)
    text += "\nTimes are as far as uiautomator can tell: one look at a screen takes a second or more.\n"
    (OUT / "report.md").write_text(text)
    print(text, flush=True)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a") as out:
            out.write(text)
    return crashes


def give_up(number, _frame):
    if number == signal.SIGALRM:
        raise TooLong(f"the run took more than {RUN_SECONDS} s")
    sys.exit(f"pair.py: signal {number}")


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    OUT.mkdir(parents=True, exist_ok=True)
    signal.signal(signal.SIGALRM, give_up)
    signal.signal(signal.SIGTERM, give_up)
    signal.alarm(RUN_SECONDS)
    report, failed, crashes = [], False, 0
    try:
        with second_emulator():
            pair = None
            try:
                for serial in (SERIAL_A, SERIAL_B):
                    prepare(serial, sys.argv[1])
                adb("forward", f"tcp:{PORT}", f"tcp:{PORT}", serial=SERIAL_A)
                adb("forward", f"tcp:{PORT_B}", f"tcp:{PORT}", serial=SERIAL_B)
                pair = Pair(report)
                pair.run()
            except (Exception, TooLong) as error:  # noqa: BLE001 - logs and report are written whatever it was
                failed = True
                if not any(line.startswith("FAILED") for line in report):
                    report.append(f"FAILED: {error}")
                traceback.print_exc()
            finally:
                signal.alarm(0)
                crashes = keep(report, pair)
                adb("forward", "--remove", f"tcp:{PORT}", serial=SERIAL_A, check=False)
                adb("forward", "--remove", f"tcp:{PORT_B}", serial=SERIAL_B, check=False)
    except (Exception, TooLong) as error:  # noqa: BLE001 - emulator B never ran
        failed = True
        report.append(f"FAILED: emulator B: {error}")
        traceback.print_exc()
        crashes = keep(report, None)
    sys.exit(1 if failed or crashes else 0)


if __name__ == "__main__":
    main()
