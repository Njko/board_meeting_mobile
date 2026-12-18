package io.github.njko.boardmeeting.liaison

import android.content.Context
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** WebRTC sur Android (bibliothèque libwebrtc empaquetée par Stream). */
class RtcAndroid(contexte: Context) : FabriqueRtc {
    private val fabrique: PeerConnectionFactory by lazy {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(contexte).createInitializationOptions())
        PeerConnectionFactory.builder().createPeerConnectionFactory()
    }

    override fun creer(serveurs: List<ServeurIce>, ecouteur: EcouteurRtc): ConnexionRtc = synchronized(Companion) {
        ConnexionAndroid(fabrique, serveurs, ecouteur)
    }

    private companion object
}

private class ConnexionAndroid(fabrique: PeerConnectionFactory, serveurs: List<ServeurIce>, private val ecouteur: EcouteurRtc) : ConnexionRtc {
    @Volatile private var canal: DataChannel? = null
    @Volatile private var ferme = false
    private val pc: PeerConnection

    init {
        val config = PeerConnection.RTCConfiguration(
            serveurs.map { s ->
                PeerConnection.IceServer.builder(s.urls).apply {
                    s.utilisateur?.let { setUsername(it) }
                    s.secret?.let { setPassword(it) }
                }.createIceServer()
            },
        )
        pc = fabrique.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(c: IceCandidate) = ecouteur.candidat(CandidatIce(c.sdp, c.sdpMid, c.sdpMLineIndex, ufragDe(c.sdp)))
            override fun onDataChannel(dc: DataChannel) {
                if (canal == null) brancher(dc)
            }

            override fun onConnectionChange(etat: PeerConnection.PeerConnectionState) {
                if (etat == PeerConnection.PeerConnectionState.FAILED || etat == PeerConnection.PeerConnectionState.CLOSED) signalerFermeture()
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
        }) ?: error("connexion WebRTC impossible")
    }

    private fun signalerFermeture() {
        if (ferme) return
        ferme = true
        ecouteur.fermee()
    }

    private fun brancher(c: DataChannel) {
        canal = c
        c.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(p0: Long) {}
            override fun onStateChange() {
                when (c.state()) {
                    DataChannel.State.OPEN -> ecouteur.canalOuvert()
                    DataChannel.State.CLOSED -> signalerFermeture()
                    else -> {}
                }
            }

            override fun onMessage(b: DataChannel.Buffer) {
                if (!b.binary) return
                val octets = ByteArray(b.data.remaining())
                b.data.get(octets)
                ecouteur.donnees(octets)
            }
        })
        if (c.state() == DataChannel.State.OPEN) ecouteur.canalOuvert()
    }

    private suspend fun creer(offre: Boolean): SessionDescription = suspendCancellableCoroutine { k ->
        val obs = object : SdpObserver {
            override fun onCreateSuccess(d: SessionDescription) = k.resume(d)
            override fun onCreateFailure(e: String?) = k.resumeWithException(IllegalStateException(e))
            override fun onSetSuccess() {}
            override fun onSetFailure(e: String?) {}
        }
        if (offre) pc.createOffer(obs, MediaConstraints()) else pc.createAnswer(obs, MediaConstraints())
    }

    private suspend fun appliquer(locale: Boolean, d: SessionDescription) = suspendCancellableCoroutine { k ->
        val obs = object : SdpObserver {
            override fun onCreateSuccess(d: SessionDescription?) {}
            override fun onCreateFailure(e: String?) {}
            override fun onSetSuccess() = k.resume(Unit)
            override fun onSetFailure(e: String?) = k.resumeWithException(IllegalStateException(e))
        }
        if (locale) pc.setLocalDescription(obs, d) else pc.setRemoteDescription(obs, d)
    }

    override suspend fun creerOffre(): String {
        brancher(pc.createDataChannel("data", DataChannel.Init()))
        val d = creer(true)
        appliquer(true, d)
        return pc.localDescription?.description ?: d.description
    }

    override suspend fun repondre(offre: String): String {
        appliquer(false, SessionDescription(SessionDescription.Type.OFFER, offre))
        val d = creer(false)
        appliquer(true, d)
        return pc.localDescription?.description ?: d.description
    }

    override suspend fun appliquerReponse(reponse: String) = appliquer(false, SessionDescription(SessionDescription.Type.ANSWER, reponse))

    override fun ajouterCandidat(c: CandidatIce) {
        if (!ferme) pc.addIceCandidate(IceCandidate(c.sdpMid ?: "0", c.sdpMLineIndex ?: 0, c.candidat))
    }

    override fun sdpLocal(): String? = pc.localDescription?.description
    override fun sdpDistant(): String? = pc.remoteDescription?.description
    override fun canalOuvert() = !ferme && canal?.state() == DataChannel.State.OPEN

    override fun envoyer(octets: ByteArray): Boolean {
        val c = canal ?: return false
        if (ferme || c.state() != DataChannel.State.OPEN) return false
        return c.send(DataChannel.Buffer(ByteBuffer.wrap(octets), true))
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
