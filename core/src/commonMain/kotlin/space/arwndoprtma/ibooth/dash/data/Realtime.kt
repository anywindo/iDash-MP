package space.arwndoprtma.ibooth.dash.data

import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonObject
import space.arwndoprtma.ibooth.dash.AppConfig

val REALTIME_TABLES = listOf("kiosk_devices", "device_commands", "transactions", "shared_outputs", "device_usage_logs")

/** Listens to Supabase Realtime postgres changes for a tenant until cancelled. */
suspend fun DashClient.watchTenant(tenant: String, onChange: (String) -> Unit) {
    var backoff = 2_000L
    while (true) {
        try {
            coroutineScope {
                val token = accessToken()
                val topic = "realtime:idash:$tenant"
                var ref = 1
                fun message(t: String, event: String, payload: Any) =
                    Frame.Text(jsonOf("topic" to t, "event" to event, "payload" to payload, "ref" to "${ref++}").toString())

                val socket = openSocket("/realtime/v1/websocket?apikey=${AppConfig.SUPABASE_PUBLISHABLE_KEY}&vsn=1.0.0")
                try {
                    val changes = REALTIME_TABLES.map {
                        jsonOf("event" to "*", "schema" to "public", "table" to it, "filter" to "tenant_id=eq.$tenant")
                    }
                    socket.send(message(topic, "phx_join", jsonOf("config" to jsonOf("postgres_changes" to changes), "access_token" to token)))
                    val heartbeat = launch {
                        var current = token
                        try {
                            while (true) {
                                delay(25_000)
                                socket.send(message("phoenix", "heartbeat", EmptyJson))
                                val next = try { accessToken() } catch (e: CancellationException) { throw e } catch (_: Exception) { continue }
                                if (next != current) {
                                    current = next
                                    socket.send(message(topic, "access_token", jsonOf("access_token" to next)))
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            socket.incoming.cancel()
                        }
                    }
                    try {
                        for (frame in socket.incoming) {
                            if (frame !is Frame.Text) continue
                            val msg = runCatching { AppJson.parseToJsonElement(frame.readText()).jsonObject }.getOrNull() ?: continue
                            val event = msg.str("event")
                            if (event == "postgres_changes") {
                                backoff = 2_000L
                                onChange(msg.obj("payload").obj("data").str("table"))
                            } else if (event == "phx_error" || event == "phx_close" ||
                                (event == "phx_reply" && msg.str("topic") == topic && msg.obj("payload").str("status") == "error")
                            ) break
                        }
                    } finally {
                        heartbeat.cancel()
                    }
                } finally {
                    socket.cancel()
                }
            }
        } catch (e: CancellationException) {
            // A socket closed underneath us can surface as cancellation; only stop when this job is cancelled.
            currentCoroutineContext().ensureActive()
        } catch (_: Exception) {
        }
        delay(backoff)
        backoff = (backoff * 2).coerceAtMost(60_000)
    }
}
