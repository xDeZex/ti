# One game on several devices

How phones and a tablet share one game. The binding design; what is built so far stands under [Built](#built).

**The idea in one paragraph.** One device hosts: it alone puts records in the log and gives them their time. Every other device holds a byte-for-byte copy of the game's file and shows what it has. A tap on a joined device is a proposal; the host saves it, and then every device, the one that asked included, gets the new line. There is no server, no account and no merging. A game that is not shared runs exactly as before and opens no socket.

## What is shared

| What | Where it lives | Who decides |
|---|---|---|
| The log | `games/<id>.jsonl`, the same bytes on every device | The host orders and times it |
| Who has which seat, who is the shared table | In memory at the host; each device keeps its own claim in `sharing.json` and says it again when it connects | Each device for itself |
| The host's time | An offset each device measures | The host's clock |
| What a device is to a game: host, follower or neither, with the code, the reign, the offset, the addresses and the claimed seats | `sharing.json`, on each device for itself | The device's user, by Share, Join, Leave and Stop |
| A battle being fought | `battles/<id>.json`, on every device; never in the log | The host orders it |
| Look, theme, which screen is open | Each device | Nobody else |

Claims are not events: they are about devices and not about the game, and a new event would make every older app read-only.

## Rules

1. **Host first.** The host writes a line to its disk, shows it, then sends it. A joined device writes the line to its own disk before showing it, and never shows its own tap before the host has saved it. So product rule 4 holds on each device: what is shown is on a disk.
2. **A proposal says what it was made of.** Commands are functions and cannot travel, so a device runs the command itself and sends the events with `base`, the number of lines it had seen. The host takes it only if that is still all there is.
3. **Two presses at once.** The host takes the first; the second is refused as stale. Its device has the new line by then and runs the command once more on the new state. If that gives the same events with the same advice, it is proposed again; if it gives nothing or something else, the tap is dropped and the screen says that somebody was faster. Equal events are only the same intention if the command names what the screen showed: whose pick it was (`pick`), which turn is ended (`endTurn`), the text or the amount that was changed (`setNote`; the timer's `changeBank`, `topUpBanks`, `setTimer` and `restartDecision`). Every new command has to keep to that. The running number of a scored objective is no difference (`meanTheSameAs`): two players may score at the same moment.
   A device has one proposal out at a time. Further taps on it wait, and run on the state after the answer. So two quick taps on a + that adds to whatever there is, as with points, count twice. A tap that names what the screen showed counts once until the first one shows: a second End turn is dropped without a word, and a second minute for a bank, or step of the timer's rules, is dropped and the screen says so.
4. **Undo is never tried again.** It goes out with the length of the log its button was drawn from. If the log has moved since, on any device and also before the tap, it is dropped and the button shows what it would take back now. Undo stays linear and common to all: anyone may take back the last act, whoever did it.
5. **Never sent twice.** When the connection drops while a proposal is out, the device does not know whether it was taken. It does not resend. The lines that come with the next connection show whether it was, and the screen says to look.
6. **The table is asked once.** What comes up unasked, whether to end the game and whether to count a long absence, comes up on the host alone, with a turn timer too. The others have the way to end the game on Score. Taking a phone out of a pocket says nothing about the table having been away.
7. **An act held back for advice survives another's act.** If the game changes under the sheet, the act is worked out again; the sheet stays if it comes to the same, and otherwise closes and says why.
8. **Nobody is locked out.** A claim decides what a device puts forward and when it calls its player. It never forbids. Any device can act for any seat and correct anything, as product rule 1 asks.

## Time

- The host stamps every record, so time per seat, phase times and the turn timer's banks come out the same on every device: they are folds of the same log.
- What runs on the screen between two acts uses the host's time: device clock plus an offset, measured by asking the host its time and taking the answer with the shortest round trip. The error is at most half that round trip, far below the second the timer shows. Nothing ticks over the network.
- A joined device passes that shifted clock to everything that takes a `Clock`. No screen or timer code knows about devices.
- The timer calls on the device that has claimed the seat, and on the shared table for all. A device alone calls for all, as now. The one function to ask is `app.sharing.claims.value.concerns(seat)` (`Claims.kt`), which is true for every seat where none is claimed. While a strategy card is followed it calls on the devices of those who have not answered, and what the whole table does, as the status phase, calls on all (`TimerSignaller`).
- When a call and a signal of the timer come within about a second, the signal alone is felt: it says more. A call that comes just before one waits for it, and is felt after all if it does not come or only sounds.
- When the offset is found out or corrected by more than 5 seconds, the countdown jumps and calls nothing: no time has passed. What passes after that is called as ever, also where the jump left nothing to count before.
- A device that is cut off shows no countdown and calls nothing, as it cannot know who is on the clock.
- A new host goes on with the offset it had, and never stamps earlier than the last record.

## Joining

A code of eight characters from an alphabet without look-alikes (`K7QM-2XRP`, 40 bits), made for the game when it is first shared and kept by every device in it. Three ways to the same thing:

- **Scan** the QR code on the host with the system's camera. It holds a link with the host's addresses, the port and the code.
- **Pick** the game from those [found on the network](#found-on-the-network), and type the code.
- **Type** address and code, for networks that carry no discovery.

### The link

`orrery://join/1/K7QM2XRP/192.168.1.20:47800,10.0.0.2:47800`: the format's version, the code, and one to four addresses, the likeliest first. A later version may write what follows its number in another way; an app that does not know it says that a newer Orrery made it.

Any app or web page can open such a link, so it is read strictly (`InvitationLink` in `:sync`): at most 200 characters, and IPv4 numbers of a private or link-local network with a port from 1024 up, never a name. So a link cannot send a device outside the local network. The addresses that one device tells another (where a host is, or the one before it was) are held to the same numbers and ports, also the device's own 127 ones, so that no host or guest can send a device to a name or out of the network; an address that somebody types is not held to this. Joining takes one tap, which says first what it ends on this device. The link of the game that this device follows already asks nothing and shows it; if its host is lost, the link's addresses are tried. That ends nothing, and whoever made the link has the code. When joining comes to nothing, Join a game holds the link's first address and code, and Join tries all its addresses again, as it does those of a game picked from the network.

The camera's app decides whether it offers a link of an own scheme, and without Orrery on the phone it leads nowhere. So Several devices says to install Orrery first, offers a second QR code for the [download page](https://github.com/xDeZex/ti/releases/latest), shown alone so that the two cannot be mixed up, and says to type the address and the code where the camera offers nothing.

### While another game is open

- **A follower** keeps its game, its host and its search for a lost one until the other host has let it in: the attempt runs beside them (`Sharing.wanted`, `SharingState.joining`). Given up or failed, it leaves all as it was. Then the game followed before is let go of as by opening another one: it is followed again when it is opened.
- **A host** stops sharing first, after the question. If the joining comes to nothing, its game is shared again by one tap, with the same code.
- Join asks the same question as a link when this device hosts or is connected.

The QR code is drawn black on white in both themes, with a margin of four modules, at medium error correction. It is encoded by `io.nayuki:qrcodegen`: MIT, no dependencies, one small jar that only encodes. The tests read the drawn picture with ZXing, which is a dependency of the tests alone.

### Found on the network

A host announces itself by DNS-SD as `_orrery._tcp` while it hosts. What can be heard by everyone on the network is the port, a name of random characters and one TXT field, the tag: eight random bytes and the first eight of the HMAC-SHA256 of them under the game's id. No player, device or game is named, and the list on Join says only "A game on this network", numbered if there are several.

- Who has the game, joined before or hosting it now after taking over, recognises the tag. Who never had it cannot, and needs only pick a row and type the code. A wrong pick ends like a wrong code.
- **Not from the code.** The code has 40 bits. An HMAC of a fixed text under it could be tried against all 10^12 codes offline in minutes on one graphics card, for anyone who once heard the announcement, and would hand them the game. Stretching the code would only make that dearer, not safe. The game's id is said only inside the sealed channel; guessing it from a tag (a time and 46656 random values) gives nothing, because it opens nothing.
- The random bytes are new at every announcement, so the same game cannot be followed from one network to another by those who do not know it.
- Anyone can announce anything, also a copy of a tag. That costs what a wrong address costs: see below on someone posing as the host.

### Who may read or write

The channel has the shape of an ephemeral key exchange with a pre-shared key, made of what the platform has (`javax.crypto`): P-256 key agreement, HKDF-SHA256 over the shared secret, the stretched code (PBKDF2-HMAC-SHA256) and the hash of both hellos, then AES-256-GCM in each direction with a key of its own and a counter as nonce.

- Whoever has another code derives other keys, and the first message does not open. The host then closes the connection. Nothing about the game, not even its name, is said before that.
- Someone listening learns nothing, also not later with the code. Someone posing as the host gets one message to try codes against, away from the network. 40 bits behind the stretching keep a neighbour out for an evening, not an attacker who has prepared for it; that would take a password-authenticated exchange, which the platform does not have, and a board game's score is not worth making one by hand.
- Everyone who has the code may do everything. There are no roles. "New code" on the host shuts out all who do not get the new one.
- Frames have a size limit, and so has the game: the host refuses what would make it larger than a guest accepts. What waits for a device that does not read is limited too. Unfinished handshakes have a time limit and are few at once (32), fewer from one address (2). A new one pushes out the oldest of those that have not sent their hello, or else the oldest, so a flood of silent connections seldom hits a guest; it raises what an attacker has to do and does not end it. And what arrives is read as strictly as a file.

This keeps neighbours on the network out. It is not meant to stop someone at the table from cheating.

## Coming and going

- **Every connection starts the same way**, whether it is the first or after sleep, a lost network or a restart: the device says how many lines it has and their hash. If the host's file begins with the same lines, it sends the rest. No session state has to survive anything.
- **The newest state wins, not the newest host.** A device that took over may be behind the others: it lost the network while the table played on, or the last act had not reached it. Its reign alone would take everybody back to its older copy. So where all the host has is the beginning of what the joining device has, that device sends the rest (`Rest`), and the host saves it, shows it and sends it to all, as it does with any line.
  - It joins only when its own lines have come back to it from the host. Until then its file is not touched, and an old host goes on hosting. What is saved on either side meanwhile is compared again: lines that came to the device's file are sent after the others, and an act on the new host makes the two copies [different](#two-copies).
  - Of several devices that bring lines at once, the host takes from each what still follows on all it has.
  - The host takes the lines in one step or not at all. If it dies in between it has some of them, and the next connection brings the others. If it cannot save them, both screens say so, the device keeps its longer game and tries again.
  - What all devices together have brought and not finished is held in memory up to one game's worth. Who goes over is let go as if the host could not save, and tries again.
  - Lines that the host's app cannot read, or that would make the game too large, are declined (`Declined`). Then the two copies count as different, because a host has to be able to read its game.
  - The lines keep their times, and the host stamps nothing earlier than the last of them. An undo names the length of the log it was drawn from, so one that was meant for the shorter log is dropped.
  - Only what belongs to the shared game is brought. A device that left has no code for it any more, and what it played alone since is a version of its own. A host that stopped sharing keeps the code, and brings what it has.
- **While not connected** a joined device shows the game as it was, says so in words, and takes no acts. It tries again by itself. It never collects taps for later: they would be made on a state that no longer holds.
- **The host leaves.** Every device has the whole log, so any of them can go on: "Host from here", offered as soon as the connection is lost, and always taken by a person. Whoever takes over is asked whether to leave out the time since then, so that a flat battery costs no player their bank. Automatic election would need a majority, and two phones have none. The new host uses the same code and a term one higher, saved with the code and the clock offset on every device; the others find it by discovery or are given its address. Every connection compares terms inside the sealed channel, and where two people took over at once, the random ids of the two hosts decide. The host with the lower pair joins the other.
  - **Who notices.** A guest's first message carries the reign it last knew and where that host can be reached. A host that hears of a higher one than its own does not let that guest in, and asks the other host itself, as a guest would, at once and then now and again while it is seen. It gives way when that host has let it in: its role goes on the disk first, it tells its guests where the game goes on, and it follows. Until then it goes on hosting, because the other may be gone for good, and a table is not to be left without a host for one that nobody can reach. An old host may have no guests that would tell it, so while it hosts and is seen, it also looks for other hosts of the game and connects to them. Whichever of the two has the lower pair then gives way, whoever connected.
  - A guest does not go back to a host with a lower reign than it knows. A new code starts anew: reigns are compared only between those who have the same one.
  - Between two devices alone, on a network that carries no discovery, nobody tells the old host. It says that nobody is connected, and is joined to the other by hand, once it has stopped sharing.
  - **The time without a host** is asked about once, on the device that took over, by the same question as a long absence, from one minute on. Left out, it is gone from the clocks, the turn timer and the banks alike, on every device. As with every such question, an act before the answer counts the time. A device that itself died meanwhile, without having seen the connection go, does not know the time and does not ask. One that disconnected, or opened another game, knows it: the time counts from then. If another device then brings acts, they decide: one made after the loss shows that the game had a host, and nothing is asked; otherwise the question is put again, as the answer to the first one counted from an older act.
  - A host with nobody connected says so on its screen, because it may be the one that is cut off. When the last connection breaks without a goodbye, the game says it too, whatever is done in it meanwhile, until somebody is back or it is shared no more.
- <a id="two-copies"></a>**Two copies went different ways,** each with a line that the other does not have, for instance after an act on the new host while the old one had saved a line that nobody received. The host's version is the game. The other device keeps its own version as a separate game and says so; nothing is thrown away. It is written in full, with an id of its own (`<id>-own1`), before the host's version takes the place of the file in one step. Whenever the process dies, there are both or the one that was, and the next connection finds the version that is kept already. All games calls it "this device's version", and the statistics leave it out. This holds for joining, joining again and giving way alike.
- **"New code"** on the host makes one, puts it on the disk and starts sharing anew with it. The devices connected at that moment are told so before the goodbye (a topic `newCode`, which an older app passes over): they read that the other device has a new code and are not offered "Host from here". One that was refused and then finds nobody there says only that it is not connected. Whoever does not get the code tries the old one in vain and can leave or join by hand; one that was not connected then is told that there may be a new one.
- **Leaving** keeps the game as a game of this device alone.
- **Opening another game** on the host, or starting one, cuts the others off until the shared one is opened there again. So it is asked about first.

## What Android asks for

As of December 2026; the sources are linked.

- **Local network.** An app that targets SDK 37 needs the runtime permission `ACCESS_LOCAL_NETWORK` to connect, to accept and to discover. At target 36, where this app is, `INTERNET` covers it and the new permission must not be asked for ([guide](https://developer.android.com/privacy-and-security/local-network-permission)). Raising the target means adding that question at Host and at Join; a refusal shows up as a connection that times out.
- **Which network.** A socket takes the routes of the default network, and beside a Wi-Fi without internet that is [mobile data](https://android.googlesource.com/platform/packages/modules/Connectivity/+/refs/heads/android13-release/service/src/com/android/server/connectivity/NetworkRanker.java). So a guest [binds its socket](https://developer.android.com/reference/android/net/Network#bindSocket(java.net.Socket)) to the Wi-Fi, or else the cable, and tries unbound when that does not get there: the device that makes the hotspot has no such `Network`, and a VPN may forbid going around it. Both attempts together have 5 seconds of the handshake's limit. It needs `ACCESS_NETWORK_STATE` alone. `CHANGE_NETWORK_STATE` [is for a network in the background](https://developer.android.com/develop/connectivity/network-ops/reading-network-state), which a Wi-Fi without internet is not as long as [no background request holds it](https://android.googlesource.com/platform/packages/modules/Connectivity/+/refs/heads/android13-release/service/src/com/android/server/connectivity/NetworkAgentInfo.java) (`isBackgroundNetwork`); if the system refuses, the unbound attempt is made.
- **In the background.** Nothing holds a connection for a phone in a pocket but a [foreground service](#out-of-sight), started while the app is visible.
- **The host** should be the device whose screen stays on, which in a game it does. The tablet on the table is the natural one.
- **Notifications** are asked for when a seat is claimed, not before. Without them a phone calls only while the app is open.
- **Scanning.** The system's camera opens the link of the QR code (an own scheme), so the app needs no camera permission and no Play services. Another app may claim the scheme, so what comes in is treated as untrusted, and the typed code always works.
- **Discovery** is [`NsdManager`](https://developer.android.com/reference/android/net/nsd/NsdManager), and a convenience: the QR code and the host's screen carry the addresses, and whatever fails is logged and finds nothing.
  - No network is named, in the search or the announcement. A hotspot the device makes itself [is no `Network`](https://developer.android.com/reference/android/net/nsd/NsdServiceInfo#getNetwork()), so a search held to one would not see it.
  - From Android 14 a found service is followed with [`registerServiceInfoCallback`](https://developer.android.com/reference/android/net/nsd/NsdManager#registerServiceInfoCallback(android.net.nsd.NsdServiceInfo,%20java.util.concurrent.Executor,%20android.net.nsd.NsdManager.ServiceInfoCallback)), which also hears of new addresses. Before, `resolveService` resolves one service at a time and refuses a second meanwhile, so they are asked in turn.
  - Wi-Fi drops multicast unless a [multicast lock](https://developer.android.com/reference/android/net/nsd/NsdManager) is held: it is, while searching or announcing, with `CHANGE_WIFI_MULTICAST_STATE`, which is never asked for. From the seventh extension of Android 13 the system takes one itself, but [only for an app on the screen](https://android.googlesource.com/platform/packages/modules/Connectivity/+/refs/heads/android16-release/service-t/src/com/android/server/NsdService.java), not for one that its service keeps running.
  - Before that extension a `resolveService` that is never answered cannot be ended, and the client that asked takes no second one. The next is asked through a new client, which the system makes for a new context.
  - Callbacks come on a thread of the system's and only pass on what they heard.
  - Only IPv4 addresses are used: an IPv6 link-local one needs a scope that a typed address has no room for.
  - It searches only while something needs it: Join on the screen, a followed game without its host (out of sight too, while the [service](#out-of-sight) runs), or a hosted game that is seen, for a second host of it. It announces only while hosting.

## Out of sight

While a game is hosted or followed, or one is being joined, a foreground service keeps the app running: `SharedGameService` in `platform`, decided by `Background`. A game that is not shared starts none, makes no notification channel and asks nothing.

**The type** is `connectedDevice` ("interactions with external devices that require a … network connection"). It needs `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` and [one of a list of prerequisites](https://developer.android.com/develop/background-work/services/fgs/service-types#connected-device); `CHANGE_WIFI_MULTICAST_STATE`, declared already for discovery, is on it. All are granted on install. It has [no time limit](https://developer.android.com/develop/background-work/services/fgs/timeout): only `dataSync`, `mediaProcessing` and `shortService` get `onTimeout`.

**Starting.** An app in the background [may not start it](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start), so it is started while the app is visible and the game is shared, and never restarted by the system. It is started when a shared game is seen and no service runs, and not at each change. It ends with sharing, by the number of the last start that has come: one that is still on its way would crash the app if it were not answered. Taking over and a new code go from one shared state to the next without the game being anything else in between, so the service runs on through both.

**How long, out of sight,** without a change (an act, a device come or gone): a follower looks for a lost host for 10 minutes, a host with nobody connected waits 1 hour, a game without an act is let go after 3 hours, and a joining is stayed for 1 minute. The service then ends; the game stays hosted or followed, and opening the app goes on. A host says goodbye, closes its socket and takes back its announcement then, and hosts again with the same code when the app is back. So a game left shared does not drain the battery for days. While the service runs the app counts as seen, and waits up to a minute between attempts, not 15 seconds.

**Its notification** is silent, says who is there, opens the game and has one button. A host: "Stop sharing". Where there is only a joining to stay for: "Cancel", which gives it up. A follower: "Disconnect", which drops the connection until the app is opened again. Until then the device looks for nobody, does not follow a new host and is not offered to host: the old one may well be there. Joining by hand that comes to nothing changes none of that. A follower that was told of a new code is not offered to host until it has joined with it: that is in `sharing.json` too, so it holds after a restart, after Disconnect and whatever a later attempt runs into. "Leave" would need the code again to take back, too much for one tap on a locked phone.

**The call** has a channel of its own, "Your turn", that vibrates and has no sound. It is shown while the app is not visible and `AppState` has a `Call`, is felt once for each key, and goes with the call or when the app is back. After 30 minutes Android takes it away, because an app that was killed cannot. Both notifications are public on the lock screen: they say only what the table knows.

**Without the notification permission** the service [runs all the same](https://developer.android.com/develop/ui/views/notifications/notification-permission); its notification is only in the system's task manager, and calls are dropped. The permission is asked once per device, by `rememberCallPermission()`, when a seat is claimed. Where notifications are off, Several devices says that the device calls only while Orrery is open, and leads to the settings.

**Stopped by the user.** From Android 14 the notification [can be swiped away](https://developer.android.com/about/versions/14/behavior-changes-all#non-dismissable-notifications) from an unlocked phone; the service goes on. "Stop" in the task manager [ends the whole app without a word](https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping), as a crash would: what the device is to the game is on the disk, and the next start goes on.

**Doze and sleep.**
- The [guide](https://developer.android.com/training/monitoring-device-state/doze-standby) says Doze suspends the network and ignores wake locks. The platform exempts a process with a foreground service from both ([network](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/core/java/android/net/NetworkPolicyManager.java), `isProcStateAllowedWhileIdleOrPowerSaveMode`; [wake locks](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/services/core/java/com/android/server/power/PowerManagerService.java), `setWakeLockDisabledStateLocked`). Makers change such things, so nothing depends on it: a device that was cut off catches up when it wakes.
- **A partial wake lock** is held while the service runs and the app is not visible. Without it the processor sleeps with the screen off, the beats stop and the host drops the device after 12 seconds, and a call comes late or not at all. It costs battery for as long as it is held, which the limits above bound.
- **No `WifiLock`.** From Android 14 the high-performance mode [is replaced by the low-latency one](https://developer.android.com/reference/android/net/wifi/WifiManager#WIFI_MODE_FULL_HIGH_PERF), which [works only with the screen on](https://developer.android.com/reference/android/net/wifi/WifiManager#WIFI_MODE_FULL_LOW_LATENCY). Wi-Fi's own power saving delays packets by far less than the silence limit.

**Updates.** As without the service: an update does not install itself at the end of its download while a game is hosted or a follower is connected. About then says that installing disconnects the devices until Orrery is opened again, and a tap on Install goes ahead. The game is hosted or followed again at the next start. A follower that has lost its host holds nothing up.

## Different versions

There are two numbers, and with either one different the two do not talk, and both screens say which device needs the update.

- **The handshake's version** (`LINK_VERSION`) covers the hellos and the frames. Each hello begins with a **head** of five bytes, `ORRY` and the version as one unsigned byte. After the first release the head stays as it is for ever; all behind it may change with the number. The rules that any later version keeps:
  - The guest speaks first, sends its head without waiting for anything, and at most 4096 bytes before it has the host's head.
  - A host that reads another version answers with its own head alone, then reads the rest of what the guest sent (no more than those 4096 bytes, within the handshake's time limit) so that closing does not lose the answer, and closes.
  - A guest that reads another version closes.
  - Each side gives the whole handshake one time limit, the guest with the connecting and for each address. A limit for each read alone would let a wrong address hold a device for minutes, a byte at a time.
  - Both heads are part of what the keys are derived from, so a version changed on the way opens nothing.
- **The protocol version** (`PROTOCOL`) covers the messages. The guest's first sealed message carries it, and the host's goodbye carries its own.
- What the guest is told stands on the Join screen. The host shows one line on the Several devices screen that goes away after a minute. A different handshake version is claimed by a device that has not shown that it has the code, so it gets that line and nothing else: fixed words, no dialog, nothing in the game. A different protocol version comes from a device with the code, and the game says it too.
- Lines are passed on as they are, never read and written again. A joined app that is older and meets an event it does not know keeps the line, and shows the game read-only up to there, as it does with any file.
- An older host that cannot read a proposal refuses it and says that the host needs the update.

## On a player's phone and on the table

Product rule 7 of [ARCHITECTURE.md](ARCHITECTURE.md#product-rules) decides what a phone is for: it saves reaching for the tablet, and it calls. It asks its player for nothing the table does not need: end the turn, pass, answer a secondary, vote, see the timer.

- **A phone is never needed.** Seats that no device claims are played from any device, as today, and a phone that is put away or runs flat holds nobody up: the next tap for that seat can be made on any other.
- Joining asks for the code, and once the game is there "Who plays on this phone?": one tap for each seat, or "Nobody". It is asked once for each game and device, and the answer can be changed under Several devices, on the host too.
- Two devices may claim the same seat, and both are called.
- A device claims one seat, several (two phones for six players), or none and is the shared table.
- On its own turn a phone looks as the app does today, with the brass End turn, and it calls: a haptic tick when the app is open, a notification when it is not.
- When it is somebody else's turn, the stage says whose, and the act for them is there but not brass ("End Ben's turn"). The same goes for a vote ("Cast Ben's vote") and for closing the secondaries of a card that somebody else played, where the device's own players stand first.
- A device without a claim behaves as a single device does today.

## Battles

A battle in a shared game is on every device in it, and any of them can do any part of it: each side places its hits and plays its cards on its own phone, or both do it on one, as at the table. No step waits for a particular phone. It leaves nothing in the log. A game that is not shared, and the odds opened from Home, have their battle on the one device, as they always had.

**What travels** is the whole battle, over the same connection as the `Topic` "battle": the fleets, the seed and the acts since. Every state and every die follows from these on each device, so dice are drawn once, by the device that begins the battle or starts it over. A mark of where it stands goes with it: a device that comes to something else, because its rules or cards are others, does not show it.

**The host orders, and need not understand.** A device that acts sends what the battle is after the act, with the id of the state it acted on. The host takes it only if that is still the state, gives it the next number and says it to everyone; so what is late or meant for a line of play that was left counts for nothing. It is the whole state and not a command, as a proposal for the log is, for three reasons. The moment numbers of a battle come round again after a step back, but an id never does. A step back, another start and putting the battle away need no words of their own. And a host whose app has another version of battles can still order, keep and hand on one that it cannot show.

- **The stamp** of a state is the reign it was ordered in, a number that counts on through all battles of the game, steps back included, and the id. The greater reign is later, then the greater number.
- **A tap shows at once** on the device where it is made, and counts when the host says it back. No false die can show in between. If somebody was faster, the screen goes to what holds and says so, unless both did the same; that is taken back at the device's next tap in the battle that counts.
- **One battle at a time** for each game. Anyone may begin, step back, start over or put it away. One that is begun takes the place of the one before, and the row that begins it says so; of two begun at once the first counts. A Done leaves the device that tapped it clean sides ([UX.md](UX.md)): a joined device clears them only when the host says that there is no battle, since until then it may not have counted.
- **Every device keeps the last state** it heard of, in `battles/<id>.json`, also that there is none, so that a battle that was put away does not come back.
- **Joining and coming back:** the host says where the battle stands behind the lines of the game, and before that the device takes no act in it. Dice that fell in the meantime lie still.
- **The host restarts, or another takes over:** each goes on from what it kept. If a device that connects knows of a later state, it brings it, and the host takes it. A takeover by itself leaves the battle's reign as it was. So what an old host did alone after somebody took over gives way once anybody has acted in the battle under the new host; before that it is the later state, is brought and goes on, as the log's lines do.
- **A host with an older app** shares no battles. A host says in its Welcome that it `can` ("battle"); under one that does not, each device has its battle to itself, as in a game that is not shared, and one line there says that the sharing device needs a newer Orrery. A battle that was shared until then goes on from its last state on each device alone. Under the next host that can, the one that went furthest is the battle of all; one begun meanwhile is, if there is no other.
- **Cut off:** the battle is shown and takes no act, as the game does, and says so in one line. A tap that was on its way may or may not have counted, and the game says that with its other taps. After Leave, or Stop sharing, it goes on alone; whoever joins again gets that of the others.
- **A battle that a device had to itself** goes to the game when that is shared, if the device showed it until then; one that was hidden behind the game of another device does not, nor by a takeover. It gets the number right after what the device knows of, in the same reign, so a battle that others had under a later host wins over it. It stays in the device's own file until the host has it and it goes on, or a joined device hears that the host has it. If it did not become that of all, it is there again when the game is this device's alone and has no other battle. One that others could not follow, being too large or without the acts it came from ([ARCHITECTURE.md](ARCHITECTURE.md#promises-to-saved-games)), stays there from the start, and the device says so.
- **Another version of battles** (`BATTLE_VERSION`): the combat screen says that there is one that this app cannot show, and that beginning another takes its place.
- **Limits:** a battle has to fit into a proposal (128 KiB), with everything said about it. Since every device plays all of it from the start, it has at most 200 acts, 10 of a unit on a side (30 fighters or infantry; the steppers of the combat screen end there), 60 ships that join, and 16,000 dice in all (`Limits.kt`). That is looked at before any of it is played. Where the fights before the last start over make it too much, they are left behind, and can no longer be stepped back to. An act that is too much even so does not count, and the screen says so; nor does a battle with larger fleets begin. A body that cannot be read, has impossible numbers or does not come to its mark changes nothing: the host answers it with what holds, a joined device ignores it, and the connection stays.

**Nobody's screen is taken over.** While a battle is on, Now has a row that leads to it. On the phone of a player who has to place hits or choose ships it says so ("Ben: 2 hits to take"), and only then does the phone call, once: whoever has the dice at hand rolls for either side. Which seat a side is, is known by its faction; without that nobody is called. An act for somebody else's player is not brass. A device that shares the game and is started again does not call for what already waited. Whoever still looks at how it ended when another puts it away, or begins a new one, keeps it until they tap Done; whoever was fighting one that another puts away is told so. The sheet for a card and hits that are being placed stay while the other side acts, unless there are other hits to place; hits that were taken just as it acted are still placed when the same question is back.

Choices that are made at the same time and kept hidden have no place yet. They would go to the host, which holds the early one, and be shown when both are in.

## Parts

| Part | Holds |
|---|---|
| `:sync` (JVM) | The join code, the sealed channel over an Okio source and sink, the messages, and host and guest as plain state machines: a message in, messages out. No sockets, threads or clock |
| `:store` | Reading, hashing and appending a game's raw lines |
| `:app` | `GameSession` is the one place where a tap becomes a record, saved here or proposed there. Sockets, discovery and notifications are in `platform` |

## Built

The core: host, join by typed address and code or by the QR code's link, play from every device, undo and redo, stop and leave. Sharing outlives the process, and connections heal by themselves. `SyncTest` in `:app` plays it with whole apps over real sockets.

- Found on the network: hosting announces (`Door.announced`), and Join lists what `Nearby` finds. `NsdNearby` in `platform` is the real one, `Nearby.kt` has the tag and what is made of the search. `Nearby.hostsOf` finds those of one game, for reconnecting and for a host that looks for a second one.
- `Sharing` (`app.sharing`) starts and ends it, `HostSide` and `GuestSide` are the two ends, `Host` and `Guest` in `:sync` decide. `GameSession.shared` is null for a game that is not shared, and nothing else tells the two apart.
- A joined device asks for the host's time every few seconds. That is also how either side notices that the other is gone: a connection that is silent for some seconds counts as lost.
- **What a device is to a game** (`Membership`, kept by `MembershipFile` in `:store`) is a fact about the game and not about the process: it holds after a restart, after a crash, and when another game was open in between. Only Leave and Stop sharing end it; if that cannot be saved, the device says so. Deleting the game takes it away, and bringing the game back from the trash gives it back: a followed game is followed again, and a hosted one shared again, when it is opened. It is on the disk before the first line of a joined game is.
- **Every opening goes through `Sharing.open`.** A game that is followed opens without taking acts, in the same step that shows it, with the offset it had; then the device looks for the host. A game that is hosted is hosted again, with the same code, reign and, if it is free, port. If that fails, the game says so and it is tried again, with the waits of a device that looks for its host; Stop sharing is offered meanwhile, and "Back to setup" is not.
- **Looking for the host again:** after half a second, then after twice as long each time up to 15 seconds, at once when the app comes to the front, and not at all while it cannot be seen, unless the [service](#out-of-sight) runs. It goes on after a lost connection, no answer, a host that stopped (it may share again) and a handshake that failed: a host that dies halfway looks the same as another code, and this code was right once. It ends for another version of the handshake or the protocol, until the app is started again or somebody joins by hand. A host with a lower reign counts as none. Beside the known addresses it tries what the network says hosts the game: a new host, or the old one at another address. The address that led to the host last comes first, and then one of each in turn, so that false announcements hold nobody up for long. A new sighting ends the wait. Only the sealed channel tells whether it is the host. What somebody asks to join is tried once. The game says once that it is cut off, and of taps that may not have counted until it is connected again; the attempts say nothing. A device that dies with a tap on its way says nothing of it after its start: the lines show whether it counted.
- **Networks that come and go:** while Several devices is shown it looks for this device's addresses every 3 seconds. Android would tell of Wi-Fi, for one more permission, but not of a hotspot the device makes itself.
- **Addresses:** `join` tries several in their order. The host tells every device where it can be reached (the `Topic` "addresses", again when it changes), and the device keeps that behind the address that worked. A device's own addresses are the private IPv4 ones of its interfaces, Wi-Fi first; those of mobile data and of tunnels are left out, by the interface's name, since nobody in the room reaches them.
- **`sharing.json` lost or damaged.** It is replaced in one step and flushed, so a killed process cannot do it. When the file cannot be read, no game without a new entry is taken for this device's own: it opens without taking acts and says that it may be another device's. One Leave makes it this device's, and joining again makes it follow. That costs a tap for each game, where the other way costs a copy that silently goes another way. When the file is gone altogether, that looks the same as never having shared: a followed game then takes acts, and the next connection keeps it beside the host's version. Nothing in the app removes the file.
- A tap made while another is under way waits, and then runs on the state the first one led to, as on a single device. If somebody else acted in between, rule 3 holds for it as well.
- Taking over (`Sharing.takeOver`), hearing of a later host (`HostStep.Later`), bringing the host what it lacks (`Rest`, `HostStep.Take`), keeping the own version (`GameFiles.keepOwnVersion`) and the new code, as under [Coming and going](#coming-and-going).
- **Claims** travel as the `Topic` "claims", whose body is the indices of the seats, "0,3". A device says its own to the host whenever it has connected; the host tells each device those of all the others, and again when they change or a device is gone. What cannot be read changes nothing, and a seat the game does not have is nobody's. `Claims` (`app.sharing.claims`) is what the screens see, and `LocalMine` what they put forward by.
- **Calls** (`Calls.kt`, `app.calls`) are worked out from the game before and after a change and the claimed seats: a turn, a pick, a secondary to answer, a vote. There is none for what was done on the device itself, one after a reconnect however much was missed, and it ends as soon as the game waits for it no longer. A device that is cut off keeps the call it had. `TickOnCall` makes it felt while the app can be seen.
- **Battles:** `SharedBattles` in `:app` holds the state and decides what counts, for the host and for a joined device; `Combatants` in front of it is what the screens use, shared or not. `SharedCourse` is the battle as it travels, `SharedBattle` what is said of it. For `:sync` it is only text: `HostStep.Battle`, `GuestStep.Battle`. `BattleSyncTest` plays it over real sockets.
- What an app can do beside the log (`can`) travels in both directions. The host says "battle" there, which `Membership.battles` keeps for when it is out of reach; a joined device says nothing yet.

Not yet, and what that means until then:

- **The permission for the local network** is not asked for. It must be before the app targets SDK 37; see [What Android asks for](#what-android-asks-for).
