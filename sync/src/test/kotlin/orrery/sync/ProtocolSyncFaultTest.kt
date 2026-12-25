package orrery.sync

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.fail
import kotlinx.serialization.json.Json
import orrery.game.GameId
import orrery.game.event.NoteSet
import orrery.game.log.Act
import orrery.game.log.GameLog
import orrery.game.log.GameState
import orrery.game.log.Record
import orrery.game.log.Redo
import orrery.game.log.Undo
import orrery.game.log.fold
import orrery.game.sheet.setNote
import orrery.store.hashOf
import orrery.store.readRecord
import orrery.testkit.CATALOG
import orrery.testkit.game

private val ID = GameId("one")

private val records = Json {
    encodeDefaults = false
    classDiscriminator = "t"
}

private fun line(record: Record) = records.encodeToString(Record.serializer(), record)

/** The host and guest state machines with queues between them that keep their order and can be lost at any point. */
private class World(private val seed: Int) {
    private val random = Random(seed)
    private val trace = mutableListOf<String>()
    private var tags = 0
    private var now = 1_000L

    private inner class Device(val name: String) {
        var lines = mutableListOf<String>()
        val versions = mutableListOf<List<String>>()
        var reign: Reign? = null
        var common = 0
        var commonWith = ""
        var host: Host? = null
        var guest: Guest? = null
        var number = 0
        val up = ArrayDeque<ToHost>()
        val down = ArrayDeque<ToGuest>()

        fun log() = GameLog(lines.drop(1).map { checkNotNull(readRecord(it)) })

        fun state(): GameState = fold(CATALOG, log())
    }

    private val devices = listOf("H", "A", "B").map(::Device)
    private var server = devices[0]
    private var term = 1
    private var next = 0

    /** Whether somebody is there to say which of two games goes on. */
    private var answered = false

    private fun note(what: String) {
        trace += "${trace.size}: $what"
    }

    private fun broken(why: String): Nothing = fail(
        "seed $seed: $why\n" + trace.joinToString("\n") + "\n" +
            devices.joinToString("\n") { it.name + " " + it.lines.size },
    )

    private fun serve(device: Device) {
        server = device
        device.reign = Reign(term, device.name)
        device.host =
            Host(
                ID,
                device.reign!!,
                device.lines.toList(),
                ::hashOf,
                common = device.common,
                commonWith = device.commonWith,
            )
    }

    private fun drop(device: Device) {
        if (device.guest == null) return
        device.guest = null
        device.up.clear()
        device.down.clear()
        server.host?.gone(device.number)?.let(::host)
    }

    private fun connect(device: Device) {
        if (device === server || device.guest != null || server.host == null) return
        device.number = ++next
        val guest = Guest({ device.lines.toList() }, { true }) { device.state() }
        device.guest = guest
        val copy = device.lines.takeIf { it.isNotEmpty() }?.let { Copy(ID, it.size, hashOf(it)) }
        guest(device, listOf(guest.hello(copy, device.reign)))
    }

    private fun host(steps: List<HostStep>) {
        for (step in steps) {
            val host = server.host!!
            val to = { number: Int -> devices.firstOrNull { it.guest != null && it.number == number } }
            when (step) {
                is HostStep.Send -> to(step.to)?.down?.addLast(step.message)

                is HostStep.HangUp -> Unit

                is HostStep.Save -> {
                    val saved = take(step.wish)
                    if (saved != null) host(host.saved(listOf(saved)))
                    host(host.answer(step.from, step.id, if (saved == null) Refusal.NotSaved else null))
                }

                is HostStep.Take -> {
                    server.lines += step.lines
                    host(host.taken(step.from, step.lines))
                }

                is HostStep.Parted -> {
                    note("${server.name} asks which game goes on")
                    if (answered || random.nextBoolean()) host.replace(step.reign)
                }

                else -> Unit
            }
            server.common = host.common
        }
    }

    private fun take(wish: Wish): String? {
        val log = server.log()
        now++
        val record = when (wish) {
            is Do -> Act(now, wish.events)
            is TakeBack -> if (wish.acts in 1 until log.liveActs.size) Undo(now, wish.acts) else null
            BringBack -> if (log.canRedo) Redo(now) else null
            Unreadable -> null
        } ?: return null
        return line(record).also { server.lines += it }
    }

    private fun guest(device: Device, steps: List<GuestStep>) {
        for (step in steps) {
            when (step) {
                is GuestStep.Send -> device.up.addLast(step.message)

                is GuestStep.Joined -> {
                    if (step.apart) {
                        device.versions += device.lines.toList()
                        device.lines = step.missing.toMutableList()
                    } else {
                        device.lines += step.missing
                    }
                    device.reign = step.reign
                }

                is GuestStep.Add -> device.lines += step.lines

                is GuestStep.Over -> {
                    note("${device.name} over ${step.why}")
                    if (step.why == Parting.Unreadable) broken("${device.name}: the two did not understand each other")
                    drop(device)
                }

                else -> Unit
            }
        }
    }

    private fun deliver(device: Device, down: Boolean): Boolean {
        val guest = device.guest ?: return false
        if (down) {
            val message = device.down.removeFirstOrNull() ?: return false
            note("${device.name} < ${message.encode().utf8().take(60)}")
            guest(device, guest.receive(readToGuest(message.encode()), now))
        } else {
            val message = device.up.removeFirstOrNull() ?: return false
            note("${device.name} > ${message.encode().utf8().take(60)}")
            host(server.host!!.receive(device.number, readToHost(message.encode()), now))
        }
        return true
    }

    private fun tap(device: Device) {
        if (device.lines.isEmpty()) return
        val state = device.state()
        val kind = random.nextInt(6)
        val tag = "t${tags++}"
        val seat = state.setup.seats.random(random).id
        note("${device.name} tap $kind $tag")
        val guest = device.guest
        if (device === server) {
            val host = server.host!!
            val wish = when (kind) {
                0 -> TakeBack(1)
                1 -> BringBack
                else -> Do(state.setNote(seat, tag))
            }
            take(wish)?.let { host(host.saved(listOf(it))) }
        } else if (guest != null) {
            guest(
                device,
                when (kind) {
                    0 -> guest.undo(1)
                    1 -> guest.redo()
                    else -> guest.act { setNote(seat, tag) }
                },
            )
        }
    }

    private fun check(had: MutableMap<String, Set<String>>) {
        for (d in devices) {
            val all = (d.versions + listOf(d.lines)).flatMap { it.drop(1) }.toSet()
            val lost = had[d.name].orEmpty() - all
            if (lost.isNotEmpty()) broken("${d.name} lost $lost")
            had[d.name] = all
            val texts = d.log().records.filterIsInstance<Act>()
                .flatMap { act -> act.events.filterIsInstance<NoteSet>().map { it.text } }
            if (texts.size != texts.toSet().size) broken("${d.name}: an act was applied twice")
        }
    }

    fun run(steps: Int) {
        val first = game(seats = 3).log.liveActs.first()
        server.lines = mutableListOf("""{"schema":1,"gameId":"one"}""", line(first))
        serve(server)
        val had = mutableMapOf<String, Set<String>>()
        repeat(steps) {
            val d = devices.random(random)
            when (random.nextInt(100)) {
                in 0..24 -> tap(d)

                in 25..79 -> deliver(d, random.nextBoolean())

                in 80..84 -> drop(d).also { note("${d.name} drops") }

                in 85..93 -> connect(d)

                94, 95 -> {
                    // The host's process dies and starts again from its file.
                    note("${server.name} restarts")
                    devices.forEach(::drop)
                    serve(server)
                }

                96, 97 -> if (d !== server && d.lines.isNotEmpty()) {
                    note("${d.name} takes over")
                    devices.forEach(::drop)
                    server.host = null
                    term++
                    d.common = d.lines.size
                    d.commonWith = d.reign!!.host
                    serve(d)
                }

                else -> Unit
            }
            check(had)
        }
        note("--- heal")
        answered = true
        var moved = true
        while (moved) {
            moved = false
            // Again for whoever was turned away until somebody has answered.
            devices.forEach(::connect)
            for (d in devices) {
                while (deliver(d, false)) moved = true
                while (deliver(d, true)) moved = true
            }
            check(had)
        }
        for (d in devices) {
            if (d !== server &&
                (d.guest == null || d.lines != server.lines)
            ) {
                broken("${d.name} is not at the host's game")
            }
            if (d !== server && d.guest!!.undecided != 0) broken("${d.name} still has a tap out")
        }
    }
}

class ProtocolSyncFaultTest {
    @Test
    fun `host and guests end with one log whatever is dropped, delayed or restarted`() {
        for (seed in 1..SEEDS) World(seed).run(STEPS)
        println("protocol fuzz: $SEEDS seeds of $STEPS steps")
    }

    private companion object {
        const val SEEDS = 1000
        const val STEPS = 300
    }
}
