#!/usr/bin/env python3
"""Plays a whole game on a booted emulator, as a table would, and photographs every screen.

play.py APK

Every step stands alone: one that fails is reported with a picture and the next goes on from a known screen, so one run
shows all that is wrong. Needs adb with one device. $SMOKE_OUT (default build/play) gets NN-name.png with the texts on
screen beside it in NN-name.txt, report.md and logcat.txt. Exit 1 when a step failed or the app
crashed.
"""

import os
import re
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "io.github.xdezex.orrery"
ACTIVITY = f"{PACKAGE}/orrery.app.MainActivity"
OUT = Path(os.environ.get("SMOKE_OUT", "build/play"))

PLAYERS = ["Alexandra", "Ben", "Christopher", "Dana", "Elisabeth", "Finn"]
FACTIONS = [
    "The Emirates of Hacan",
    "The Naalu Collective",
    "The Argent Flight",
    "The Nekro Virus",
    "The Council Keleres - Xxcha",
    "The Universities of Jol-Nar",
]
WINNER = PLAYERS[0]
OBJECTIVES = ["Corner the Market", "Develop Weaponry", "Diversify Research", "Erect a Monument", "Expand Borders"]
SECRETS = ["Adapt New Strategies", "Cut Supply Lines", "Forge an Alliance"]
# Homes on the outer ring, as six players have them.
MAP = (
    "26 39 35 24 64 40 41 20 42 37 43 21 44 36 45 63 67 19 "
    "1 25 27 2 29 28 3 31 30 4 33 32 5 34 38 6 47 48"
)


# A time of the turn timer, which changes by itself.
CLOCK = re.compile(r"(Bank )?\+?\d+:\d\d")
# How the timer's strip on top of a game says its clock, which tells which nodes are the strip's.
SPOKEN = re.compile(r".+: .*(left|in the bank|over time)(, paused)?")


class Missing(Exception):
    pass


def adb(*args, check=True, binary=False):
    done = subprocess.run(["adb", *args], capture_output=True, timeout=120)
    if check and done.returncode:
        raise RuntimeError(f"adb {' '.join(args)}: {done.stderr.decode(errors='replace').strip()}")
    return done.stdout if binary else done.stdout.decode(errors="replace")


class Node:
    def __init__(self, element):
        self.text = (element.get("text") or "").strip()
        self.description = (element.get("content-desc") or "").strip()
        self.package = element.get("package") or ""
        self.kind = element.get("class") or ""
        self.box = tuple(map(int, re.findall(r"-?\d+", element.get("bounds") or "[0,0][0,0]")))
        self.clickable = element.get("clickable") == "true"
        self.scrollable = element.get("scrollable") == "true"
        # The boxes of the panes that scroll and hold it, the innermost last.
        self.panes = []

    @property
    def width(self):
        return self.box[2] - self.box[0]

    @property
    def height(self):
        return self.box[3] - self.box[1]

    @property
    def middle(self):
        return (self.box[0] + self.box[2]) // 2, (self.box[1] + self.box[3]) // 2

    def says(self, wanted):
        """WANTED is the whole text, or a pattern for the whole text."""
        said = [t for t in (self.text, self.description) if t]
        if isinstance(wanted, re.Pattern):
            return any(wanted.fullmatch(t) for t in said)
        return wanted in said


class Player:
    def __init__(self):
        self.shots = 0
        self.report = []
        self.failed = 0
        self.advice = set()
        self.nodes = []
        size = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1]
        self.density = int(re.findall(r"\d+", adb("shell", "wm", "density"))[-1]) / 160
        self.say(f"Screen {size[0]}x{size[1]} px, density {self.density}")

    def say(self, line):
        print(f"play: {line}", flush=True)
        self.report.append(line)

    # --- seeing

    def look(self):
        """What is on screen now. A dump fails now and then while something moves."""
        for _ in range(12):
            adb("shell", "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml", check=False)
            try:
                root = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml", binary=True))
            except (ET.ParseError, RuntimeError):
                time.sleep(0.5)
                continue
            self.nodes = [n for n in self.read(root, []) if n.width > 0 and n.height > 0]
            return self.nodes
        raise RuntimeError("the screen could not be read")

    def read(self, element, panes):
        for child in element.findall("node"):
            node = Node(child)
            node.panes = panes
            yield node
            yield from self.read(child, [*panes, node.box] if node.scrollable else panes)

    def beside(self, node):
        """NODE stands in a tablet's side pane, the right two fifths of Now, which is there to be looked at."""
        right = max(n.box[2] for n in self.nodes)
        return right >= 840 * self.density and node.box[0] >= right * 0.62

    def on_screen(self, wanted, main=False):
        """The node that says WANTED; of several one outside the side pane, and with MAIN only such a one."""
        said = self.saying(wanted)
        ahead = [n for n in said if not self.beside(n)]
        return next(iter(ahead if main else ahead or said), None)

    def outside_strip(self):
        """All but the timer's strip: it names who is on the clock, takes no choice and changes by itself."""
        strips = [n.box for n in self.nodes if SPOKEN.fullmatch(n.description)]
        return [
            n for n in self.nodes
            if not any(
                s[0] <= n.box[0] and s[1] <= n.box[1] and s[2] >= n.box[2] and s[3] >= n.box[3] for s in strips
            )
        ]

    def saying(self, wanted):
        """The nodes that say WANTED, none of them in the strip, but for the strip's own button."""
        nodes = self.nodes if wanted in ("Pause", "Resume") else self.outside_strip()
        return [n for n in nodes if n.says(wanted)]

    def texts(self, nodes=None):
        nodes = self.nodes if nodes is None else nodes
        said = [t for n in nodes for t in dict.fromkeys((n.text, n.description)) if t]
        return list(dict.fromkeys(said))

    def still(self):
        """The texts that do not change by themselves, to tell whether the screen is another one."""
        return [t for t in self.texts(self.outside_strip()) if not CLOCK.fullmatch(t)]

    def sees(self, wanted, main=False):
        self.look()
        return self.on_screen(wanted, main)

    def answer_advice(self):
        """The app advises and never blocks: the table goes on, and the report keeps what it was told."""
        anyway = self.on_screen("Anyway")
        if not anyway:
            return False
        cancel = self.on_screen("Cancel")
        told = [n.text for n in self.nodes if n.text and cancel and 0 < cancel.box[1] - n.box[1] < 400 * self.density]
        told = next((t for t in reversed(told) if t.endswith(".")), "?")
        if told not in self.advice:
            self.advice.add(told)
            self.say(f"Advice: {told}")
            self.shot("advice", look=False)
        self.press(anyway)
        self.look()
        return True

    def wait(self, wanted, seconds=8, main=False):
        deadline = time.monotonic() + seconds
        while True:
            self.look()
            # The sheet lies over the whole screen, and a tap beside it would only close it.
            self.answer_advice()
            node = self.on_screen(wanted, main)
            if node or time.monotonic() > deadline:
                return node

    def find(self, wanted, seconds=6, main=False):
        """Waits for WANTED and then scrolls for it, in every pane that scrolls: down first, then up."""
        node = self.wait(wanted, seconds, main)
        if node:
            return node
        for pane in [n.box for n in self.nodes if n.scrollable and n.height > 150 * self.density]:
            for down in (True, False):
                for _ in range(25):
                    before = self.still()
                    self.scroll(pane, down)
                    node = self.sees(wanted, main)
                    if node:
                        return node
                    if self.still() == before:
                        break
        raise Missing(f"{getattr(wanted, 'pattern', wanted)!r} is not there; on screen: {' | '.join(self.texts())}")

    # --- doing

    def press(self, node):
        x, y = node.middle
        adb("shell", "input", "tap", str(x), str(y))

    def around(self, node):
        """The panes that scroll and hold NODE."""
        left, top, right, bottom = node.box
        return [
            n.box for n in self.nodes
            if n.scrollable and n.box != node.box and n.box[0] <= left and n.box[1] <= top
            and n.box[2] >= right and n.box[3] >= bottom
        ]

    def bring_in(self, wanted, node, main=False):
        """A row half out of its pane is scrolled into view, as nobody taps the sliver that shows."""
        for _ in range(3):
            _, top, _, bottom = node.box
            # By the tree, not by the boxes: a small button scrolled past the edge is listed with a box outside its pane.
            if not node.panes:
                return node
            pane = node.panes[-1]
            above, below = top - pane[1] < 3, pane[3] - bottom < 3
            if above == below:
                return node
            self.scroll(pane, down=below, part=0.25)
            moved = self.sees(wanted, main)
            if not moved or moved.box == node.box:
                return moved or self.find(wanted, main=main)
            node = moved
        return node

    def tap(self, wanted, seconds=6, main=False):
        """With MAIN, never in the side pane: its rows name the players too, and are nothing to choose."""
        node = self.bring_in(wanted, self.find(wanted, seconds, main), main)
        self.press(node)
        time.sleep(0.4)
        return node

    def tap_last(self, wanted):
        """Of several that say the same, the one furthest down: a choice stands below the list that names it."""
        first = self.find(wanted, main=True)
        # In its own pane: a tablet names the same players in the other one.
        pane = min(self.around(first), key=lambda b: (b[2] - b[0]) * (b[3] - b[1]), default=None)
        same = [
            n for n in self.saying(wanted)
            if not self.beside(n) and (pane is None or pane in self.around(n))
        ]
        # The ballot also names who votes next, which is nothing to tap.
        self.press(([n for n in same if self.is_button(n)] or same)[-1])
        time.sleep(0.4)

    def is_button(self, node):
        left, top, right, bottom = node.box
        return any(
            n.clickable and n.box[0] <= left and n.box[1] <= top and n.box[2] >= right and n.box[3] >= bottom
            for n in self.nodes
        )

    def undo_label(self):
        return self.on_screen(re.compile("Undo: .*"))

    def scroll(self, box, down=True, part=0.5):
        left, top, right, bottom = box
        # Off the middle, where a field or a map would take the swipe.
        x = left + int((right - left) * 0.03) + 4
        margin = int((bottom - top) * (1 - part) / 2)
        high, low = top + margin, bottom - margin
        start, end = (low, high) if down else (high, low)
        adb("shell", "input", "swipe", str(x), str(start), str(x), str(end), "500")
        time.sleep(0.5)

    def key(self, name):
        adb("shell", "input", "keyevent", name)
        time.sleep(0.5)

    def write(self, text):
        adb("shell", "input", "text", "'" + text.replace("'", "'\\''").replace(" ", "%s") + "'")
        time.sleep(0.5)

    def hide_keyboard(self):
        if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
            self.key("KEYCODE_BACK")

    def rename(self, field, text):
        self.tap(field)
        self.key("KEYCODE_MOVE_END")
        adb("shell", "input", "keyevent", *["KEYCODE_DEL"] * 14)
        self.write(text)

    def field(self, label=None):
        """The first text field in view, or the one that carries LABEL."""
        fields = [n for n in self.look() if n.kind.endswith("EditText")]
        if label:
            mark = self.on_screen(label)
            if not mark:
                raise Missing(f"no field {label!r}")
            fields.sort(key=lambda n: abs(n.middle[1] - mark.middle[1]) + abs(n.middle[0] - mark.middle[0]))
        if not fields:
            raise Missing(f"no text field; on screen: {' | '.join(self.texts())}")
        self.press(fields[0])
        time.sleep(0.6)

    # --- keeping

    def shot(self, name, look=True):
        if look:
            self.look()
        self.shots += 1
        stem = OUT / f"{self.shots:03d}-{name}"
        stem.with_suffix(".png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
        stem.with_suffix(".txt").write_text("\n".join(self.texts()) + "\n")

    def pages(self, name, most=8, of=None):
        """The whole of a screen that scrolls: one picture per page, in the largest pane, or in the one that holds OF."""
        self.shot(name)
        held = self.around(self.on_screen(of)) if of else None
        for page in range(2, most + 1):
            panes = held if of else [n.box for n in self.nodes if n.scrollable and n.height > 150 * self.density]
            if not panes:
                return
            # Of the panes that hold OF the innermost, of all panes the largest.
            pane = (min if of else max)(panes, key=lambda b: (b[2] - b[0]) * (b[3] - b[1]))
            before = self.still()
            self.scroll(pane)
            self.look()
            if self.still() == before:
                return
            self.shot(f"{name}-p{page}", look=False)

    def crashes(self):
        log = adb("logcat", "-b", "crash", "-d", check=False)
        return len(re.findall(rf"Process: {re.escape(PACKAGE)}(?:,|$)|>>> {re.escape(PACKAGE)} <<<", log, re.M))

    def step(self, name, act, *args):
        began = time.monotonic()
        try:
            act(*args)
            self.say(f"ok: {name} ({time.monotonic() - began:.0f} s)")
        except Exception as error:  # noqa: BLE001 - whatever it was, the next step still runs
            self.failed += 1
            self.say(f"FAILED: {name}: {error}")
            if not isinstance(error, Missing):
                traceback.print_exc()
            try:
                self.shot("failed-" + re.sub(r"\W+", "-", name))
            except Exception as second:  # noqa: BLE001
                self.say(f"no picture of it: {second}")

    # --- the way around

    def start(self):
        adb("shell", "am", "start", "-W", "-n", ACTIVITY)

    def to(self, destination):
        """One of the four destinations of a game, from wherever this is."""
        for _ in range(6):
            tab = self.sees(destination)
            if tab and self.on_screen("Tools") and self.on_screen("Players"):
                self.press(tab)
                time.sleep(0.6)
                return
            running = self.on_screen("Continue") if self.at_home() else None
            if running:
                self.press(running)
                time.sleep(1)
                continue
            self.key("KEYCODE_BACK")
            if PACKAGE not in {n.package for n in self.look()}:
                self.start()
        raise Missing(f"no way to {destination}; on screen: {' | '.join(self.texts())}")

    def at_home(self):
        """Home, at its top or scrolled to the archive's row."""
        return self.on_screen("New game") and (self.on_screen("About") or self.on_screen("All in the archive"))

    def tool(self, name):
        self.to("Tools")
        self.tap(name)

    def board(self):
        """Score with no ledger open: a tap on the destination where one already is closes it."""
        self.to("Score")
        self.to("Score")

    def ledger(self, seat):
        """From the board, as a second tap on a standings row would close the ledger again."""
        self.board()
        self.tap(re.compile(rf"\d+\. {seat} \d+"))


# --- the evening


def set_up(p):
    p.wait("New game", 60)
    p.shot("home-empty")
    p.tap("New game")
    p.pages("setup-defaults")
    p.tap("6 players")
    p.tap("Prophecy of Kings")
    p.tap("Thunder's Edge")
    p.tap(re.compile(r"Galactic events: .*"))
    p.shot("galactic-events-picker")
    p.tap(re.compile(r"Minor Factions|Age of Commerce"))
    p.tap("Back")


def name_players(p):
    for number, name in enumerate(PLAYERS, 1):
        # A seat opens by a tap on its row, and closes the one that was open.
        p.tap(f"Player {number}")
        p.rename(f"Name of player {number}", name)
        if number == 2:
            p.shot("setup-typing-a-name")
        p.hide_keyboard()


def choose_factions(p):
    for number, faction in enumerate(FACTIONS, 1):
        p.tap(PLAYERS[number - 1])
        p.tap(re.compile(rf"Faction of player {number}: .*"))
        if number == 1:
            p.pages("faction-picker", most=3)
            p.key("KEYCODE_BACK")
            p.tap(re.compile(rf"Faction of player {number}: .*"))
        p.field()
        p.write(faction.split(" - ")[0].split()[-1] if number != 5 else "Keleres")
        if number in (1, 5):
            p.shot("faction-search")
        p.hide_keyboard()
        p.tap(re.compile(re.escape(faction) + ".*"))
    p.tap(PLAYERS[0])
    p.tap("Setup checklist of player 1")
    p.shot("setup-checklist")
    p.tap("Close")
    p.pages("setup-filled")


def begin(p):
    p.tap("Start")
    if not p.wait("Round 1, Strategy phase", 15):
        raise Missing(f"the game did not start: {p.texts()}")


def table_button(p, word):
    """Pause and Resume are in the table view, also without a timer."""
    p.tool("Table view")
    p.wait("Leave table view")
    p.tap(word)
    p.tap("Leave table view")


def timer(p):
    """Switched on while the game is paused, as a screen with a running clock is never still enough to be read. One
    picture of it running, taken blind, and off again, so that nothing ticks for the rest of the evening."""
    table_button(p, "Pause")
    p.tool("Timer")
    p.tap("Turn timer")
    p.pages("timer", most=3)
    p.to("Now")
    p.shot("timer-paused")
    # Pause takes the place of Resume, so the same spot stops the clock again.
    button = p.find("Resume")
    p.press(button)
    time.sleep(3)
    p.shot("timer-running", look=False)
    p.press(button)
    time.sleep(1)
    p.tool("Timer")
    p.tap("Turn timer")
    table_button(p, "Resume")


def strategy(p, number):
    # The round's order of picks: the winner plays Imperial once, and Politics moves the speaker.
    order = ["Imperial", "Politics", "Leadership", "Technology", "Trade", "Warfare", "Construction", "Diplomacy"]
    if number == 1:
        p.pages("strategy-first-pick", most=3)
    for turn in range(6):
        for card in order:
            node = p.on_screen(re.compile(rf"\d {card}(, \d+ trade goods)?")) if p.look() else None
            if node:
                # The seats' rows name the cards they hold, so a card that is gone is not looked for again.
                order.remove(card)
                p.press(node)
                time.sleep(0.5)
                break
        else:
            raise Missing(f"no card to pick; on screen: {p.texts()}")
        if number <= 2 and turn == 2:
            p.shot(f"strategy-r{number}-half-picked")
    p.wait("Turn order")
    if number <= 2:
        p.pages(f"strategy-r{number}-turn-order", most=3)
    p.tap("Start action phase")


def name_speaker(p, seat):
    for _ in range(4):
        p.find("New speaker")
        # The list may still be moving, and a tap then only stops it.
        time.sleep(1.5)
        question = p.sees("New speaker")
        if not question:
            continue
        # A follower's tile further down says the same name.
        below = [n for n in p.nodes if n.says(seat) and n.box[1] >= question.box[3] and not p.beside(n)]
        if not below:
            raise Missing(f"{seat} is not offered as speaker; on screen: {p.texts()}")
        before = p.undo_label().text
        p.press(below[0])
        time.sleep(1)
        # The question may also be gone because it scrolled away, so the act has to show.
        p.look()
        if p.undo_label().text != before:
            return
    raise Missing(f"{seat} does not become speaker")


def actions(p, number, during=None):
    """Turns until everyone has passed. DURING is called once, on a player's second turn."""
    played, shown = set(), set()

    def once(name):
        if number <= 2 and name not in shown:
            shown.add(name)
            p.pages(f"r{number}-{name}", most=3)

    for _ in range(90):
        p.look()
        if p.answer_advice():
            continue
        done = p.on_screen("Everyone's done")
        if done:
            # Asked before the pictures, which scroll the heading off a phone.
            politics = p.on_screen(re.compile(r"\w+ plays 3 Politics"))
            once("secondaries")
            # In round 3 nobody is named, to see what the app says to that.
            if number < 3 and politics:
                name_speaker(p, "Ben" if number == 1 else "Alexandra")
            answered = [n for n in p.look() if re.fullmatch(r"\w+: (Done|Skip)", n.description)]
            for node in answered[::2][:2] if number == 1 else []:
                p.press(node)
                time.sleep(0.5)
            once("secondaries-answered")
            if p.sees("Everyone's done"):
                p.press(p.on_screen("Everyone's done"))
                time.sleep(0.5)
            continue
        if p.on_screen(re.compile(r"Round \d+, Status phase")):
            return
        play = p.on_screen(re.compile(r"Play \w+"))
        if play:
            once("turn")
            played.add(play.text or play.description)
            p.press(play)
            time.sleep(0.5)
            continue
        if during and len(played) >= 3:
            during, now = None, during
            now()
            p.to("Now")
            continue
        end, leave = p.on_screen("End turn"), p.on_screen("Pass")
        if not end and p.on_screen("Status phase"):
            p.tap("Status phase")
            continue
        if not end:
            raise Missing(f"nothing to do in a turn; on screen: {p.texts()}")
        # Whoever has played ends the turn once, and passes when it comes round again.
        turns = p.turns = getattr(p, "turns", 0) + 1
        if turns % 12 and len(played) < 6:
            p.press(end)
        else:
            once("some-passed") if len(played) >= 6 and turns % 3 == 0 else None
            p.press(leave)
        time.sleep(0.5)
    raise Missing("the action phase does not end")


def status(p, number, objective):
    """Scoring and revealing inside the status steps on Now, and the card just turned up scored on Score."""
    p.to("Now")
    if number == 1:
        p.pages("status", most=3)
        p.tap("Ben: secret objective")
        p.pages("status-secret-sheet", most=2)
        p.tap("Close")
    if number == 2:
        p.tap(f"Dana: {OBJECTIVES[0]}")
        p.tap("Dana: secret objective")
        p.tap(SECRETS[2])
        p.shot("status-scored")
    p.tap("Scoring done")
    if number == 1:
        p.shot("status-reveal")
    p.tap("Reveal objective")
    if number == 1:
        p.shot("objective-list")
        p.field()
        p.write("Corn")
        p.shot("objective-search")
        p.hide_keyboard()
    p.tap(re.compile(re.escape(objective) + r" · stage \d"))
    if number == 1:
        p.pages("status-at-the-table", most=3)
    p.board()
    if number == 1:
        p.tap("Reveal an objective")
        p.shot("score-reveal")
        p.tap("Close")
    p.tap(f"{WINNER}: {objective}")
    if number % 2:
        p.tap(f"Ben: {objective}")
    p.pages(f"score-r{number}", most=6 if number in (1, 3) else 1)


def secret(p, seat, name):
    p.ledger(seat)
    if name == SECRETS[0]:
        # A tablet has the ledger in the narrower pane, so the pages are of the pane with this row.
        p.find("Score a secret")
        p.pages("ledger", most=3, of="Score a secret")
        end = f"{seat} plus 1"
        p.bring_in(end, p.find(end))
        p.shot("ledger-end")
    p.tap("Score a secret")
    p.tap(name)
    p.to("Score")


def points(p, seat, *sources):
    p.ledger(seat)
    for source in sources:
        # A source worth a set number is one row, one that varies has steppers.
        p.tap(re.compile(re.escape(source) + r" (\+1|plus 1)"))
        p.answer_advice() if p.look() else None
    p.shot("ledger-points")


def leave_status(p):
    p.to("Now")
    # With the custodians still there, the agendas are the way to leave differently.
    p.tap("All done: Agenda phase" if p.sees("All done: Agenda phase") else "Agenda phase")


def agenda(p, number):
    """Two agendas: one voted on by everyone, one elected."""
    if not p.wait("First agenda", 10):
        raise Missing(f"no agenda phase; on screen: {p.texts()}")
    if number == 1:
        p.shot("agenda-empty")
    p.field()
    p.write("Fleet" if number == 1 else "Minister")
    p.shot("agenda-search")
    p.hide_keyboard()
    p.tap("Fleet Regulations" if number == 1 else "Minister of Commerce")
    p.pages("agenda-ballot", most=3)
    p.tap("Rider or prediction")
    p.tap("Ben", main=True)
    if number == 1:
        p.tap("For")
    else:
        p.tap_last("Dana")
    p.pages("agenda-rider", most=3)
    p.tap("Add")
    for turn in range(8):
        if p.sees(re.compile(r"Record .*|(Tie|No votes): .*")):
            break
        if turn == 3:
            p.tap("Abstain")
            continue
        p.tap_last("Against" if turn == 1 and number == 1 else "For" if number == 1 else "Christopher")
        p.tap("7" if turn == 0 else "3")
        if turn == 0:
            p.pages("agenda-voting", most=3)
        p.tap("Cast")
    p.pages("agenda-result", most=3)
    p.tap(re.compile(r"Record .*"))
    p.wait("Second agenda")
    p.pages("agenda-second", most=2)
    p.tap("Agenda not listed")
    p.tap("Open agenda")
    for _ in range(8):
        if p.sees(re.compile(r"No votes: .*")):
            break
        p.tap("Abstain")
    p.pages("agenda-nobody-voted", most=2)
    p.tap(re.compile(r"Record .*"))
    p.shot("agendas-done")
    p.tap(re.compile(r"Start round \d"))


def table_view(p):
    p.tool("Table view")
    p.wait("Leave table view")
    if p.on_screen("Stand"):
        p.tap("Stand")
    p.shot("table-stand")
    p.tap("Day")
    p.shot("table-stand-day")
    p.tap("Night")
    p.tap("Flat")
    p.shot("table-flat")
    p.tap("Turn the middle")
    p.shot("table-flat-middle-turned")
    for _ in range(3):
        p.tap("Turn the middle")
    p.tap("Shift the seats")
    p.shot("table-flat-shifted")
    ending = p.sees("End turn")
    p.press(ending)
    time.sleep(1)
    p.shot("table-flat-next-turn")
    play = p.sees(re.compile(r"Play \w+"))
    if play:
        p.press(play)
        time.sleep(1)
        p.pages("table-flat-secondaries", most=3)
        p.tap("Everyone's done")
    p.tap("Pause")
    p.shot("table-paused")
    p.tap("Resume")
    p.tap("Stand")
    p.shot("table-stand-again")
    p.tap("Leave table view")


def table_strategy(p):
    """Flat outside a turn: the phase's own panel."""
    p.tool("Table view")
    p.wait("Leave table view")
    p.shot("table-stand-strategy")
    p.tap("Flat")
    p.shot("table-flat-strategy")
    p.tap("Stand")
    p.tap("Leave table view")
    p.to("Now")


def sheets(p):
    p.to("Players")
    p.shot("players")
    p.tap(WINNER)
    p.pages("sheet-empty")
    p.to("Players")
    p.tap(WINNER)
    for _ in range(3):
        p.tap("Trade goods plus 1")
    p.tap("Tactic plus 1")
    p.tap(f"Add planet to {WINNER}")
    p.field("Planet name")
    p.write("Mecatol")
    p.shot("sheet-planet-search")
    p.hide_keyboard()
    p.tap(re.compile(rf"Add Mecatol Rex to {WINNER}.*"))
    p.tap("Close")
    # A planet arrives exhausted.
    p.tap(re.compile(rf"Ready Mecatol Rex for {WINNER}"))
    p.shot("sheet-planet")
    p.tap(f"Add technology to {WINNER}")
    p.pages("sheet-technologies", most=3)
    p.tap("Neural Motivator")
    p.tap("Close")
    p.tap(f"Add relic to {WINNER}")
    p.tap("Shard of the Throne")
    p.tap("Close")
    p.pages("sheet-filled")


def combat(p):
    p.tool("Combat odds")
    p.shot("combat-empty")
    for unit, count in (("Attacker Dreadnought", 2), ("Attacker Fighter", 3), ("Defender Cruiser", 3)):
        for _ in range(count):
            p.tap(f"More: {unit}")
    p.wait(re.compile("Attacker wins .*"), 15)
    p.pages("combat")
    p.tool("Combat odds")
    # A phone holds the acts in a menu.
    if not p.sees("Swap sides"):
        p.tap("More")
    p.tap("Swap sides")
    p.shot("combat-swapped")
    p.tap("Ground")
    p.pages("combat-ground", most=2)


def reference(p):
    p.tool("Reference")
    p.shot("reference")
    p.field()
    p.write("sard")
    time.sleep(1)
    p.shot("reference-search")
    p.hide_keyboard()
    p.tap("Sardakk Norr")
    p.pages("reference-faction", most=4)
    p.to("Tools")


def seats(p):
    p.tool("Seats")
    p.pages("seats", most=4)


def expedition(p):
    p.tool("Expedition")
    p.pages("expedition")
    p.tool("Expedition")
    p.tap("Influence")
    p.shot("expedition-who")
    p.tap(f"{WINNER} claims Influence")
    p.wait("Roll")
    p.shot("expedition-roll-due")
    p.tap("Real die")
    p.shot("expedition-real-die")
    p.tap("The die shows 10")
    p.shot("expedition-rolled")
    p.tap("OK")
    p.pages("expedition-after")
    p.tap(re.compile("Styx goes to Ben"))
    p.shot("styx")


def restart(p):
    p.to("Score")
    p.look()
    before = p.still()
    adb("shell", "am", "force-stop", PACKAGE)
    p.start()
    p.wait("Tools", 60)
    p.shot("restarted")
    after = p.still()
    if before != after:
        raise Missing(f"another screen after the restart: before {before}, after {after}")


def turned(p):
    """The device is turned while a turn is on."""
    p.to("Now")
    adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    adb("shell", "settings", "put", "system", "user_rotation", "1")
    time.sleep(3)
    p.shot("turned-now")
    p.to("Score")
    p.shot("turned-score")
    p.tool("Table view")
    p.shot("turned-table")
    p.key("KEYCODE_BACK")


def turn_back(p):
    """A step of its own: it runs whatever became of `turned`, whose failure is still photographed as it lay."""
    adb("shell", "settings", "put", "system", "user_rotation", "0")
    time.sleep(3)


def timeline(p, name):
    p.tool("Timeline")
    p.tap("Acts")
    p.pages(f"timeline-{name}", most=2)
    p.tap("Correct")
    p.pages("timeline-correct", most=2)
    for i, form in enumerate(("Points", "Speaker", "Turn and passing", "Strategy cards", "Counters")):
        p.tap(form)
        p.pages(f"timeline-correct-{i}", most=3)
        p.key("KEYCODE_BACK")
    p.tap("Summary")
    p.pages(f"summary-{name}", most=6)


def rewind(p):
    p.tool("Timeline")
    p.tap("Acts")
    # A tap on an act offers the way back to it. The acts stand under the headings, read from the left.
    head = p.wait(re.compile(r"Round \d+"))
    acts = [
        n for n in p.nodes
        if n.text and n.box[0] >= head.box[0] and n.box[1] >= head.box[3] and not re.fullmatch(r"Round \d+", n.text)
    ]
    p.press(sorted(acts, key=lambda n: (n.box[1], n.box[0]))[2])
    p.tap(re.compile(r"Rewind to here.*"))
    p.wait("Rewind")
    p.shot("rewind-asked")
    p.tap("Cancel")


def laws(p, number):
    p.tool("Laws")
    p.pages(f"laws-r{number}", most=2)


def win(p):
    """Points until the app asks whether that is the end."""
    p.ledger(WINNER)
    for _ in range(10):
        if p.sees("End game"):
            break
        p.tap(f"{WINNER} plus 1")
    p.shot("end-asked")
    p.tap("End game")
    if not p.wait("Game summary"):
        raise Missing(f"ending the game does not lead to the winner on Now; on screen: {p.texts()}")
    p.shot("won-now")
    p.board()
    p.shot("won-score")
    p.tool("Table view")
    p.shot("won-table")
    p.key("KEYCODE_BACK")


def archive(p):
    p.tool("All games")
    p.shot("home-finished")
    p.tap("All in the archive")
    p.pages("archive")
    p.tap(re.compile("Export all games"))
    save = None
    for _ in range(20):
        p.look()
        save = next((n for n in p.nodes if n.says(re.compile("save", re.I)) and n.package != PACKAGE), None)
        if save:
            break
        time.sleep(1)
    if not save:
        raise Missing(f"no file picker; on screen: {p.texts()}")
    p.shot("export-picker", look=False)
    p.press(save)
    if not p.wait(re.compile(r"1 game exported\..*"), 20):
        raise Missing(f"nothing says that the export worked; on screen: {p.texts()}")
    p.shot("exported")
    files = adb("shell", "find /sdcard/ -name '*.orrery*' -size +0").split()
    if not files:
        raise Missing("no exported file on the device")
    p.say(f"Exported {files[0]}: {adb('shell', 'wc', '-l', files[0]).split()[0]} lines")
    p.tap(re.compile(r"More: .*"))
    p.tap("Delete")
    p.wait(re.compile("Undo: deleted .*"))
    p.shot("archive-deleted")
    p.tap(re.compile("Undo: deleted .*"))
    p.wait(re.compile(r"More: Finished.*"))
    p.key("KEYCODE_BACK")


def home(p):
    for _ in range(6):
        p.look()
        if p.at_home():
            return
        p.key("KEYCODE_BACK")
        if PACKAGE not in {n.package for n in p.look()}:
            p.start()
    raise Missing(f"no way home; on screen: {p.texts()}")


def galaxy(p):
    home(p)
    p.tap("Galaxy and draft")
    p.shot("galaxy-empty")
    p.field()
    # In pieces: the keyboard drops the end of a long line.
    for tile in MAP.split():
        p.write(tile + " ")
    p.hide_keyboard()
    p.pages("galaxy-map", most=4)
    tile = p.find(re.compile(r".*Mecatol Rex.*"))
    p.press(tile)
    time.sleep(1)
    p.shot("galaxy-tile")
    p.tap("Pull list")
    p.pages("galaxy-pull-list", most=3)
    p.tap("Draft")
    p.pages("draft-setup", most=3)
    p.tap("Start draft")
    p.pages("draft-picking", most=5)


def home_tools(p):
    home(p)
    p.tap("New game")
    p.shot("setup-second-game")
    p.tap(", ".join(PLAYERS))
    p.shot("setup-same-group")
    p.key("KEYCODE_BACK")
    p.tap("About")
    p.pages("about", most=2)
    p.key("KEYCODE_BACK")


def evening(p):
    p.step("new game", set_up, p)
    p.step("names", name_players, p)
    p.step("factions", choose_factions, p)
    p.step("start", begin, p)
    p.step("timer", timer, p)
    p.to("Now")

    p.step("strategy, round 1", strategy, p, 1)
    p.step("actions, round 1", actions, p, 1, lambda: [
        p.step("player sheets", sheets, p),
        p.step("combat", combat, p),
        p.step("reference", reference, p),
        p.step("seats", seats, p),
    ])
    p.step("custodians and a secret", lambda: [points(p, WINNER, "Custodians token"), secret(p, WINNER, SECRETS[0])])
    p.to("Now")
    p.step("status, round 1", status, p, 1, OBJECTIVES[0])
    p.step("to the agendas", leave_status, p)
    p.step("agendas, round 1", agenda, p, 1)
    p.step("laws", laws, p, 1)

    p.to("Now")
    p.step("table view while picking", table_strategy, p)
    p.step("strategy, round 2", strategy, p, 2)
    p.step("table view", table_view, p)
    p.to("Now")
    p.step("actions, round 2", actions, p, 2, lambda: [
        p.step("expedition", expedition, p),
        p.step("restart", restart, p),
        p.step("turned", turned, p),
        p.step("turned back", turn_back, p),
        p.step("timeline", timeline, p, "running"),
        p.step("rewind", rewind, p),
    ])
    p.step("secret, round 2", secret, p, WINNER, SECRETS[1])
    p.to("Now")
    p.step("status, round 2", status, p, 2, OBJECTIVES[1])
    p.step("to the agendas again", leave_status, p)
    p.step("agendas, round 2", agenda, p, 2)
    p.step("laws, round 2", laws, p, 2)

    p.to("Now")
    p.step("strategy, round 3", strategy, p, 3)
    p.step("actions, round 3", actions, p, 3)
    p.step("status, round 3", status, p, 3, OBJECTIVES[2])
    p.step("the end", win, p)
    p.step("timeline at the end", timeline, p, "finished")
    p.step("archive", archive, p)
    p.step("galaxy", galaxy, p)
    p.step("home", home_tools, p)


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    OUT.mkdir(parents=True, exist_ok=True)
    adb("wait-for-device")
    adb("logcat", "-G", "16M")
    # A slow runner makes System UI "not respond"; that dialog would cover the app.
    adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
    # A player types on the glass, and the keyboard covers what it covers.
    adb("shell", "settings", "put", "secure", "show_ime_with_hard_keyboard", "1")
    adb("install", sys.argv[1])
    p = Player()
    p.start()
    try:
        evening(p)
    except Exception as error:  # noqa: BLE001 - the pictures so far are still worth having
        p.failed += 1
        p.say(f"FAILED: the evening ended early: {error}")
        p.shot("failed-evening")
    finally:
        crashes = p.crashes()
        p.say(f"{p.shots} pictures, {p.failed} failed steps, {crashes} crashes")
        (OUT / "report.md").write_text("".join(f"- {line}\n" for line in p.report))
        (OUT / "logcat.txt").write_text(adb("logcat", "-b", "all", "-d", check=False))
        summary = os.environ.get("GITHUB_STEP_SUMMARY")
        if summary:
            with open(summary, "a") as out:
                out.write("".join(f"- {line}\n" for line in p.report))
    sys.exit(1 if p.failed or crashes else 0)


if __name__ == "__main__":
    main()
