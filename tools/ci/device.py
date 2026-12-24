"""What play.py and pair.py share: adb, what a screen says, and the way around the app."""

import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "io.github.xdezex.orrery"
ACTIVITY = f"{PACKAGE}/orrery.app.MainActivity"


# A time of the turn timer, which changes by itself.
CLOCK = re.compile(r"(Bank )?\+?\d+:\d\d")
# How the timer's strip on top of a game says its clock, which tells which nodes are the strip's.
SPOKEN = re.compile(r".+: .*(left|in the bank|over time)(, paused)?")


class Missing(Exception):
    pass


def adb(*args, serial=None, check=True, binary=False):
    if serial:
        args = ("-s", serial, *args)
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


class Device:
    """One Android device, seen and touched as a player would: by the texts on its screen."""

    def __init__(self, out, serial=None, tag="play", report=None):
        """Without SERIAL adb's own choice: the only device there is, or $ANDROID_SERIAL."""
        self.serial = serial
        self.out = out
        self.tag = tag
        self.shots = 0
        self.report = [] if report is None else report
        self.advice = set()
        self.nodes = []
        size = re.findall(r"(\d+)x(\d+)", self.adb("shell", "wm", "size"))[-1]
        self.density = int(re.findall(r"\d+", self.adb("shell", "wm", "density"))[-1]) / 160
        self.say(f"Screen {size[0]}x{size[1]} px, density {self.density}")

    def adb(self, *args, **options):
        return adb(*args, serial=self.serial, **options)

    def say(self, line):
        print(f"{self.tag}: {line}", flush=True)
        self.report.append(line)

    # --- seeing

    def look(self):
        """What is on screen now. A dump fails now and then while something moves."""
        for _ in range(12):
            self.adb("shell", "rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml", check=False)
            try:
                root = ET.fromstring(self.adb("exec-out", "cat", "/sdcard/ui.xml", binary=True))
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
        self.adb("shell", "input", "tap", str(x), str(y))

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

    def scroll(self, box, down=True, part=0.5):
        left, top, right, bottom = box
        # Off the middle, where a field or a map would take the swipe.
        x = left + int((right - left) * 0.03) + 4
        margin = int((bottom - top) * (1 - part) / 2)
        high, low = top + margin, bottom - margin
        start, end = (low, high) if down else (high, low)
        self.adb("shell", "input", "swipe", str(x), str(start), str(x), str(end), "500")
        time.sleep(0.5)

    def key(self, name):
        self.adb("shell", "input", "keyevent", name)
        time.sleep(0.5)

    def write(self, text):
        self.adb("shell", "input", "text", "'" + text.replace("'", "'\\''").replace(" ", "%s") + "'")
        time.sleep(0.5)

    def hide_keyboard(self):
        if "mInputShown=true" in self.adb("shell", "dumpsys", "input_method"):
            self.key("KEYCODE_BACK")

    # --- keeping

    def shot(self, name, look=True):
        if look:
            self.look()
        self.shots += 1
        self.capture(self.out / f"{self.shots:03d}-{name}")

    def capture(self, stem):
        """The screen as last looked at: STEM.png and its texts in STEM.txt."""
        stem.with_suffix(".png").write_bytes(self.adb("exec-out", "screencap", "-p", binary=True))
        stem.with_suffix(".txt").write_text("\n".join(self.texts()) + "\n")

    def crashes(self):
        log = self.adb("logcat", "-b", "crash", "-d", check=False)
        return len(re.findall(rf"Process: {re.escape(PACKAGE)}(?:,|$)|>>> {re.escape(PACKAGE)} <<<", log, re.M))

    # --- the way around

    def start(self):
        self.adb("shell", "am", "start", "-W", "-n", ACTIVITY)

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
