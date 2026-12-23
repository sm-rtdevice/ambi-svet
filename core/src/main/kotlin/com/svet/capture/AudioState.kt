package com.svet.capture

class AgcState {
    var gainDb = 0.0
}

class NoiseGateState {
    var attenuationDb = 0.0
}

class AudioState {
    val agc = AgcState()
    val gate = NoiseGateState()
}
