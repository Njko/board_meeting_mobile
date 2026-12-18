package io.github.njko.boardmeeting.liaison

import dev.onvoid.webrtc.CreateSessionDescriptionObserver
import dev.onvoid.webrtc.PeerConnectionFactory
import dev.onvoid.webrtc.PeerConnectionObserver
import dev.onvoid.webrtc.RTCAnswerOptions
import dev.onvoid.webrtc.RTCConfiguration
import dev.onvoid.webrtc.RTCDataChannel
import dev.onvoid.webrtc.RTCDataChannelBuffer
import dev.onvoid.webrtc.RTCDataChannelInit
import dev.onvoid.webrtc.RTCDataChannelObserver
import dev.onvoid.webrtc.RTCDataChannelState
import dev.onvoid.webrtc.RTCIceCandidate
import dev.onvoid.webrtc.RTCIceServer
import dev.onvoid.webrtc.RTCOfferOptions
import dev.onvoid.webrtc.RTCPeerConnection
import dev.onvoid.webrtc.RTCPeerConnectionState
import dev.onvoid.webrtc.RTCSdpType
import dev.onvoid.webrtc.RTCSessionDescription
import dev.onvoid.webrtc.SetSessionDescriptionObserver
import dev.onvoid.webrtc.media.audio.AudioDeviceModule
import dev.onvoid.webrtc.media.audio.AudioLayer
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** WebRTC sur ordinateur (Windows, Linux, macOS) avec webrtc-java. */
object RtcBureau : FabriqueRtc {
    // Pas de son : module audio factice (sinon l'initialisation échoue sur une machine sans carte son).
    private val fabrique by lazy { PeerConnectionFactory(AudioDeviceModule(AudioLayer.kDummyAudio)) }

    override fun creer(serveurs: List<ServeurIce>, ecouteur: EcouteurRtc): ConnexionRtc = ConnexionBureau(fabrique, serveurs, ecouteur)
}

private class ConnexionBureau(fabrique: PeerConnectionFactory, serveurs: List<ServeurIce>, private val ecouteur: EcouteurRtc) : ConnexionRtc {
    @Volatile private var canal: RTCDataChannel? = null
    @Volatile private var ferme = false
    private val pc: RTCPeerConnection

    init {
        val config = RTCConfiguration()
        config.iceServers = serveurs.map { s ->
            RTCIceServer().apply {
                urls = s.urls
                s.utilisateur?.let { username = it }
                s.secret?.let { password = it }
            }
        }
        pc = fabrique.createPeerConnection(config, object : PeerConnectionObserver {
            override fun onIceCandidate(candidate: RTCIceCandidate) {
                ecouteur.candidat(CandidatIce(candidate.sdp, candidate.sdpMid, candidate.sdpMLineIndex, ufragDe(candidate.sdp)))
            }

            override fun onDataChannel(dataChannel: RTCDataChannel) {
                if (canal == null) brancher(dataChannel)
            }

            override fun onConnectionChange(state: RTCPeerConnectionState) {
                if (state == RTCPeerConnectionState.FAILED || state == RTCPeerConnectionState.CLOSED) signalerFermeture()
            }
        })
    }

    private fun signalerFermeture() {
        if (ferme) return
        ferme = true
        ecouteur.fermee()
    }

    private fun brancher(c: RTCDataChannel) {
        canal = c
        c.registerObserver(object : RTCDataChannelObserver {
            override fun onBufferedAmountChange(sentDataSize: Long) {}
            override fun onStateChange() {
                when (c.state) {
                    RTCDataChannelState.OPEN -> ecouteur.canalOuvert()
                    RTCDataChannelState.CLOSED -> signalerFermeture()
                    else -> {}
                }
            }

            override fun onMessage(buffer: RTCDataChannelBuffer) {
                val b = buffer.data
                val octets = ByteArray(b.remaining())
                b.get(octets)
                if (buffer.binary) ecouteur.donnees(octets)
            }
        })
        if (c.state == RTCDataChannelState.OPEN) ecouteur.canalOuvert()
    }

    private suspend fun creer(offre: Boolean): RTCSessionDescription = suspendCancellableCoroutine { k ->
        val obs = object : CreateSessionDescriptionObserver {
            override fun onSuccess(description: RTCSessionDescription) = k.resume(description)
            override fun onFailure(error: String) = k.resumeWithException(IllegalStateException(error))
        }
        if (offre) pc.createOffer(RTCOfferOptions(), obs) else pc.createAnswer(RTCAnswerOptions(), obs)
    }

    private suspend fun appliquer(locale: Boolean, d: RTCSessionDescription) = suspendCancellableCoroutine { k ->
        val obs = object : SetSessionDescriptionObserver {
            override fun onSuccess() = k.resume(Unit)
            override fun onFailure(error: String) = k.resumeWithException(IllegalStateException(error))
        }
        if (locale) pc.setLocalDescription(d, obs) else pc.setRemoteDescription(d, obs)
    }

    override suspend fun creerOffre(): String {
        brancher(pc.createDataChannel("data", RTCDataChannelInit()))
        val d = creer(true)
        appliquer(true, d)
        return pc.localDescription?.sdp ?: d.sdp
    }

    override suspend fun repondre(offre: String): String {
        appliquer(false, RTCSessionDescription(RTCSdpType.OFFER, offre))
        val d = creer(false)
        appliquer(true, d)
        return pc.localDescription?.sdp ?: d.sdp
    }

    override suspend fun appliquerReponse(reponse: String) = appliquer(false, RTCSessionDescription(RTCSdpType.ANSWER, reponse))

    override fun ajouterCandidat(c: CandidatIce) {
        if (!ferme) pc.addIceCandidate(RTCIceCandidate(c.sdpMid ?: "0", c.sdpMLineIndex ?: 0, c.candidat))
    }

    override fun sdpLocal(): String? = pc.localDescription?.sdp
    override fun sdpDistant(): String? = pc.remoteDescription?.sdp
    override fun canalOuvert() = !ferme && canal?.state == RTCDataChannelState.OPEN

    override fun envoyer(octets: ByteArray): Boolean {
        val c = canal ?: return false
        if (ferme || c.state != RTCDataChannelState.OPEN) return false
        return try {
            c.send(RTCDataChannelBuffer(ByteBuffer.wrap(octets), true))
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun fermer() {
        ferme = true
        try {
            canal?.close()
            pc.close()
        } catch (_: Exception) {
        }
    }
}

