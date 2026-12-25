package io.github.derlocke_ng.kiwi.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.SecureRandom
import java.util.Base64

/**
 * This phone's own SSH key for the boot systems (kiwi-server's docs/design/unlock-kit.md): Ed25519, made on
 * the phone; only [public] leaves it. A boot system lets it run the command `unlock` and nothing else.
 */
class SshKey private constructor(private val private: Ed25519PrivateKeyParameters) {
    /** The 32 bytes it is made of: they rest sealed, never in plain text. */
    val seed: ByteArray get() = private.encoded

    /** The key's public half as SSH writes it (string "ssh-ed25519", string the 32 bytes). */
    val blob: ByteArray = sshStrings(ALG.toByteArray(), private.generatePublicKey().encoded)

    /** `ssh-ed25519 AAAA…`, as `POST /api/unlock/key` takes it. */
    val public: String = "$ALG " + Base64.getEncoder().encodeToString(blob)

    /** [data] signed, as SSH sends a signature (string "ssh-ed25519", string the 64 bytes). */
    fun sign(data: ByteArray): ByteArray {
        val signer = Ed25519Signer()
        signer.init(true, private)
        signer.update(data, 0, data.size)
        return sshStrings(ALG.toByteArray(), signer.generateSignature())
    }

    override fun toString(): String = "SshKey"

    companion object {
        const val ALG = "ssh-ed25519"

        fun new(): SshKey = SshKey(Ed25519PrivateKeyParameters(SecureRandom()))

        fun of(seed: ByteArray): SshKey = try {
            SshKey(Ed25519PrivateKeyParameters(seed, 0))
        } catch (e: Exception) {
            throw KiwiException(Problem.WrongKey, e)
        }

        internal fun sshStrings(vararg parts: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            DataOutputStream(out).use { d -> parts.forEach { d.writeInt(it.size); d.write(it) } }
            return out.toByteArray()
        }
    }
}

/**
 * How this controller's unlock kit stands (`kit` in `GET /api/unlock`, kiwi-server 2.349): its [sum] changes
 * when what is inside does; [key] whether the control node has this phone's SSH key; the machines whose boot
 * system has it ([ready]) and those still waiting for it ([waits]). Nothing secret.
 */
data class KitState(val sum: String, val key: Boolean, val ready: List<String>, val waits: List<String>)

/**
 * A machine of the kit, without its LUKS password: where its boot system waits and the key it shows there. [pq]:
 * whether its dropbear has a post-quantum key exchange (kiwi-server 673), null where not known yet: tried.
 */
data class KitMachine(
    val name: String,
    val addresses: List<String>,
    val port: Int,
    val hostKey: String,
    val ready: Boolean,
    val pq: Boolean? = null,
    /** Where the same boot system answers through a master on the VPN, with the same host key (kiwi-server's backlog 209). */
    val tunnels: List<KitTunnel> = emptyList(),
)

/** A boot system's tunnel: [master]'s VPN address and the machine's own port there. The master passes bytes only. */
data class KitTunnel(val master: String, val address: String, val port: Int)

/** The kit as fetched: the age file only the controller key opens, its [sum], and the key it is for ([forKey]). */
class KeptKit(val blob: ByteArray, val sum: String, val forKey: String) {
    override fun toString(): String = "KeptKit($sum)"
}

/** The kit opened, in memory only for as long as it is needed: the machines and their passwords. */
class OpenedKit(
    val made: Long,
    val sum: String,
    val machines: List<KitMachine>,
    private val passwords: Map<String, String>,
    /** The masters' login for Allow once; null where this phone may not use it (its person is no admin, or an older kiwi-server). */
    val allow: KitAllow? = null,
) {
    fun password(machine: String): String? = passwords[machine]
    override fun toString(): String = "OpenedKit(${machines.size})"
}

/**
 * The unlock kit (kiwi-server's docs/design/unlock-kit.md): what this phone needs to send a waiting machine
 * its LUKS password itself, when the control node is the one that waits. Fetched while the control node is
 * up, kept as the encrypted file it came as.
 */
object UnlockKit {
    /** The kit's state, or null where the control node has no kit (older than 2.349). */
    fun state(api: ControlApi): KitState? {
        val answer = api.call("GET", "/api/unlock")
        when (answer.status) {
            200 -> {}
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> return null
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
        val kit = answer.json["kit"] as? JsonObject ?: return null
        return KitState(kit.text("sum").orEmpty(), kit.flag("key"), kit.texts("ready"), kit.texts("waits"))
    }

    /** Give the control node this phone's SSH key ([public] null: take it away). The job that writes it, or "". */
    fun setKey(api: ControlApi, public: String?): String {
        val answer = api.call("POST", "/api/unlock/key", JsonObject(mapOf("public" to (public?.let { JsonPrimitive(it) } ?: JsonNull))))
        return when (answer.status) {
            200 -> answer.text("job").orEmpty()
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
    }

    /** The kit for [key]'s controller, as the control node sends it: never opened here. */
    fun fetch(api: ControlApi, key: AgeKey): KeptKit {
        val answer = api.call("GET", "/api/unlock/kit")
        when (answer.status) {
            200 -> {}
            401, 403 -> throw KiwiException(Problem.LoggedOut)
            404, 405 -> throw KiwiException(Problem.OldControlNode)
            else -> throw KiwiException(Problem.Refused, said = answer.text("error"))
        }
        val blob = try {
            Base64.getDecoder().decode(answer.text("kit").orEmpty())
        } catch (e: IllegalArgumentException) {
            throw KiwiException(Problem.BadAnswer, e)
        }
        if (blob.isEmpty()) throw KiwiException(Problem.BadAnswer)
        return KeptKit(blob, answer.text("sum").orEmpty(), key.public)
    }

    /** The way of a [KitTunnel] that is the same through every master. */
    const val EVERY_MASTER = "vpn"

    private fun machineOf(m: JsonObject): KitMachine? {
        val name = m.text("name")?.takeIf { it.isNotEmpty() } ?: return null
        return KitMachine(
            name = name,
            addresses = m.texts("addresses"),
            port = (m["port"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 2222,
            hostKey = m.text("host_key").orEmpty(),
            ready = m.flag("ready"),
            pq = (m["pq"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull(),
            // an address as numbers only: nothing is looked up for a password's way
            tunnels = m.objects("tunnels").mapNotNull { t ->
                val address = t.text("address")?.takeIf { '/' !in it && Range.parse(it) != null } ?: return@mapNotNull null
                val port = (t["port"] as? JsonPrimitive)?.content?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return@mapNotNull null
                KitTunnel(t.text("master").orEmpty(), address, port)
            } + listOfNotNull(
                // one address through every master (kiwi-server 1066); null while no master carries it
                (m["boot"] as? JsonObject)?.let { b ->
                    val address = b.text("address")?.takeIf { '/' !in it && Range.parse(it) != null } ?: return@let null
                    val port = (b["port"] as? JsonPrimitive)?.content?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return@let null
                    KitTunnel(EVERY_MASTER, address, port)
                },
            ),
        )
    }

    /**
     * Where [machines]' boot systems answer and the keys they show, without any password: enough to see that one waits
     * while Kiwi is locked and the control node silent. [whereFrom] reads it.
     */
    fun where(machines: List<KitMachine>, allow: KitAllow? = null): String = JsonObject(
        listOfNotNull(
            allow?.let { a ->
                "allow" to JsonObject(
                    mapOf(
                        "address" to JsonPrimitive(a.address), "port" to JsonPrimitive(a.port), "user" to JsonPrimitive(a.user),
                        "masters" to JsonArray(a.hostKeys.map { JsonObject(mapOf("host_key" to JsonPrimitive(it))) }),
                    ),
                )
            },
            "machines" to JsonArray(
                machines.map { m ->
                    JsonObject(
                        mapOf(
                            "name" to JsonPrimitive(m.name), "addresses" to JsonArray(m.addresses.map { JsonPrimitive(it) }), "port" to JsonPrimitive(m.port),
                            "host_key" to JsonPrimitive(m.hostKey), "ready" to JsonPrimitive(m.ready), "pq" to JsonPrimitive(m.pq),
                            "tunnels" to JsonArray(m.tunnels.map { JsonObject(mapOf("master" to JsonPrimitive(it.master), "address" to JsonPrimitive(it.address), "port" to JsonPrimitive(it.port))) }),
                        ),
                    )
                },
            ),
        ).toMap(),
    ).toString()

    /** What [where] wrote; empty where it is none. */
    fun whereFrom(text: String): List<KitMachine> =
        runCatching { Json.parseToJsonElement(text).jsonObject.objects("machines").mapNotNull(::machineOf) }.getOrDefault(emptyList())

    /** The masters' login for Allow once in what [where] wrote; null where there is none. */
    fun allowFrom(text: String): KitAllow? = runCatching { AllowOnce.of(Json.parseToJsonElement(text).jsonObject["allow"] as? JsonObject) }.getOrNull()

    /** The kit opened with the controller key that it was fetched for. */
    fun open(kit: KeptKit, key: AgeKey): OpenedKit {
        val inside = try {
            Json.parseToJsonElement(key.open(kit.blob).decodeToString()).jsonObject
        } catch (e: KiwiException) {
            throw e
        } catch (e: Exception) {
            throw KiwiException(Problem.BadAnswer, e)
        }
        val passwords = mutableMapOf<String, String>()
        val machines = inside.objects("machines").mapNotNull { m ->
            machineOf(m)?.also { k -> m.text("password")?.let { passwords[k.name] = it } }
        }
        val made = (inside["made"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
        return OpenedKit(made, inside.text("sum").orEmpty().ifEmpty { kit.sum }, machines, passwords, AllowOnce.of(inside["allow"] as? JsonObject))
    }
}
