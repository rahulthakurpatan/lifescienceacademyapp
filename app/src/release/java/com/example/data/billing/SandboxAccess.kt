package com.example.data.billing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Release binaries cannot observe or accept sandbox membership. */
internal object SandboxAccess {
    fun observe(uid: String): Flow<Boolean> = flowOf(false)
}
