package com.scribelocal.engine

import java.util.concurrent.atomic.AtomicReference

object NativeEngineSlot {
    private val owner = AtomicReference<String?>(null)

    fun acquire(name: String) {
        if (!owner.compareAndSet(null, name)) {
            throw EngineException(
                "Cannot load $name: ${owner.get()} is still loaded. Release it first."
            )
        }
    }

    fun release(name: String) {
        owner.compareAndSet(name, null)
    }

    fun current(): String? = owner.get()
}

fun defaultThreadCount(): Int =
    Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
