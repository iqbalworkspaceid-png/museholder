package com.museholder.app.data

/**
 * Protobuf envelopes of the Muse Noise gateway, hand-encoded with
 * [ProtoWire] (no protobuf dependency needed).
 *
 * Field numbers verified from the public muse-cli descriptors
 * (noise_transport.proto / noise_envelope.proto):
 *
 * - NoiseTransportFrame: 1=chunk_id int64, 2=chunk_index uint32,
 *   3=total_chunks uint32, 4=payload bytes
 * - ServiceRequest: 1=service enum, 2=payload bytes
 * - ServiceResponse: 1=payload bytes
 * - ServiceFrame: 1=stream_id int64, 2=request, 3=response,
 *   4=body_chunk, 5=reset (oneof "kind")
 * - Header: 1=key string, 2=value string
 * - ApplicationRequest: 1=verb string, 2=path string,
 *   3=headers repeated, 4=body bytes, 5=end_body bool
 * - ApplicationResponse: 1=status int32, 2=headers repeated,
 *   3=body bytes, 4=end_body bool
 * - BodyChunk: 1=data bytes, 2=end_body bool
 * - Reset: 1=code enum, 2=reason string
 *
 * Service ids: daemon 0, sentinel 1, vault 2, authd 3, ssh_access 4, yolk 5.
 */
object NoiseEnvelope {

    object Service {
        const val DAEMON = 0
        const val SENTINEL = 1
        const val VAULT = 2
        const val AUTHD = 3
        const val SSH_ACCESS = 4
        const val YOLK = 5
    }

    /** One frame on the wire: a (possibly chunked) encrypted ServiceRequest/Response. */
    data class TransportFrame(
        val chunkId: Long,
        val chunkIndex: Int,
        val totalChunks: Int,
        val payload: ByteArray
    ) {
        fun encode(): ByteArray {
            val out = mutableListOf<Byte>()
            ProtoWire.writeVarintField(out, 1, chunkId)
            ProtoWire.writeVarintField(out, 2, chunkIndex.toLong())
            ProtoWire.writeVarintField(out, 3, totalChunks.toLong())
            ProtoWire.writeBytes(out, 4, payload)
            return ProtoWire.run { out.toByteArray() }
        }

        companion object {
            fun decode(bytes: ByteArray): TransportFrame {
                val r = ProtoWire.Reader(bytes)
                var chunkId = 0L
                var chunkIndex = 0
                var totalChunks = 1
                var payload = ByteArray(0)
                while (!r.atEnd) {
                    val tag = r.readTag()
                    if (tag == 0) break
                    when (tag shr 3) {
                        1 -> chunkId = r.readVarint()
                        2 -> chunkIndex = r.readVarint().toInt()
                        3 -> totalChunks = r.readVarint().toInt()
                        4 -> payload = r.readBytes()
                        else -> r.skipField(tag and 0x7)
                    }
                }
                return TransportFrame(chunkId, chunkIndex, totalChunks, payload)
            }
        }
    }

    data class Header(val key: String, val value: String) {
        fun encodeInto(out: MutableList<Byte>) {
            ProtoWire.writeString(out, 1, key)
            ProtoWire.writeString(out, 2, value)
        }

        companion object {
            fun decode(bytes: ByteArray): Header {
                val r = ProtoWire.Reader(bytes)
                var key = ""
                var value = ""
                while (!r.atEnd) {
                    val tag = r.readTag()
                    if (tag == 0) break
                    when (tag shr 3) {
                        1 -> key = r.readString()
                        2 -> value = r.readString()
                        else -> r.skipField(tag and 0x7)
                    }
                }
                return Header(key, value)
            }
        }
    }

    data class ApplicationRequest(
        val verb: String,
        val path: String,
        val headers: List<Header>,
        val body: ByteArray,
        val endBody: Boolean
    ) {
        fun encode(): ByteArray {
            val out = mutableListOf<Byte>()
            ProtoWire.writeString(out, 1, verb)
            ProtoWire.writeString(out, 2, path)
            headers.forEach { h ->
                val hb = mutableListOf<Byte>()
                h.encodeInto(hb)
                ProtoWire.writeBytes(out, 3, ProtoWire.run { hb.toByteArray() })
            }
            ProtoWire.writeBytes(out, 4, body)
            ProtoWire.writeBool(out, 5, endBody)
            return ProtoWire.run { out.toByteArray() }
        }
    }

    data class ApplicationResponse(
        val status: Int,
        val headers: List<Header>,
        val body: ByteArray,
        val endBody: Boolean
    ) {
        companion object {
            fun decode(bytes: ByteArray): ApplicationResponse {
                val r = ProtoWire.Reader(bytes)
                var status = 0
                val headers = mutableListOf<Header>()
                var body = ByteArray(0)
                var endBody = false
                while (!r.atEnd) {
                    val tag = r.readTag()
                    if (tag == 0) break
                    when (tag shr 3) {
                        1 -> status = r.readVarint().toInt()
                        2 -> headers.add(Header.decode(r.readBytes()))
                        3 -> body = r.readBytes()
                        4 -> endBody = r.readBool()
                        else -> r.skipField(tag and 0x7)
                    }
                }
                return ApplicationResponse(status, headers, body, endBody)
            }
        }
    }

    data class BodyChunk(val data: ByteArray, val endBody: Boolean) {
        companion object {
            fun decode(bytes: ByteArray): BodyChunk {
                val r = ProtoWire.Reader(bytes)
                var data = ByteArray(0)
                var endBody = false
                while (!r.atEnd) {
                    val tag = r.readTag()
                    if (tag == 0) break
                    when (tag shr 3) {
                        1 -> data = r.readBytes()
                        2 -> endBody = r.readBool()
                        else -> r.skipField(tag and 0x7)
                    }
                }
                return BodyChunk(data, endBody)
            }
        }
    }

    data class Reset(val code: Int, val reason: String) {
        companion object {
            fun decode(bytes: ByteArray): Reset {
                val r = ProtoWire.Reader(bytes)
                var code = 0
                var reason = ""
                while (!r.atEnd) {
                    val tag = r.readTag()
                    if (tag == 0) break
                    when (tag shr 3) {
                        1 -> code = r.readVarint().toInt()
                        2 -> reason = r.readString()
                        else -> r.skipField(tag and 0x7)
                    }
                }
                return Reset(code, reason)
            }
        }
    }

    /** One ServiceFrame: exactly one of request/response/bodyChunk/reset is set. */
    sealed class ServiceFrameKind {
        data class Request(val value: ApplicationRequest) : ServiceFrameKind()
        data class Response(val value: ApplicationResponse) : ServiceFrameKind()
        data class BodyChunk(val value: NoiseEnvelope.BodyChunk) : ServiceFrameKind()
        data class Reset(val value: NoiseEnvelope.Reset) : ServiceFrameKind()
    }

    data class ServiceFrame(val streamId: Long, val kind: ServiceFrameKind) {
        fun encode(): ByteArray {
            val out = mutableListOf<Byte>()
            ProtoWire.writeVarintField(out, 1, streamId)
            when (val k = kind) {
                is ServiceFrameKind.Request ->
                    ProtoWire.writeBytes(out, 2, k.value.encode())
                else -> throw IllegalArgumentException("hanya Request yang bisa di-encode")
            }
            return ProtoWire.run { out.toByteArray() }
        }

        companion object {
            fun decode(bytes: ByteArray): ServiceFrame {
                val r = ProtoWire.Reader(bytes)
                var streamId = 0L
                var kind: ServiceFrameKind? = null
                while (!r.atEnd) {
                    val tag = r.readTag()
                    if (tag == 0) break
                    when (tag shr 3) {
                        1 -> streamId = r.readVarint()
                        3 -> kind = ServiceFrameKind.Response(
                            ApplicationResponse.decode(r.readBytes())
                        )
                        4 -> kind = ServiceFrameKind.BodyChunk(
                            BodyChunk.decode(r.readBytes())
                        )
                        5 -> kind = ServiceFrameKind.Reset(Reset.decode(r.readBytes()))
                        else -> r.skipField(tag and 0x7)
                    }
                }
                return ServiceFrame(
                    streamId,
                    kind ?: throw IllegalArgumentException("ServiceFrame tanpa kind")
                )
            }
        }
    }

    /** Encodes ServiceRequest{service, payload}. */
    fun encodeServiceRequest(service: Int, payload: ByteArray): ByteArray {
        val out = mutableListOf<Byte>()
        // proto3 omits default-valued fields: service 0 (daemon) is the
        // default, so it is left out exactly like the reference client does.
        if (service != 0) {
            ProtoWire.writeVarintField(out, 1, service.toLong())
        }
        ProtoWire.writeBytes(out, 2, payload)
        return ProtoWire.run { out.toByteArray() }
    }

    /** Decodes ServiceResponse{payload} and returns the payload bytes. */
    fun decodeServiceResponse(bytes: ByteArray): ByteArray {
        val r = ProtoWire.Reader(bytes)
        var payload = ByteArray(0)
        while (!r.atEnd) {
            val tag = r.readTag()
            if (tag == 0) break
            when (tag shr 3) {
                1 -> payload = r.readBytes()
                else -> r.skipField(tag and 0x7)
            }
        }
        return payload
    }
}
