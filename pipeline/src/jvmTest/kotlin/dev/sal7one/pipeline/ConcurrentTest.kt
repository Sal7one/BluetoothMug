package dev.sal7one.pipeline

import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*
class ConcurrentTest {
    @Test fun concurrentProducersShareOneLane() = runBlocking {
        val lane = Pipeline(CoroutineScope(coroutineContext + Dispatchers.Default), capacity = 256)
        val active = java.util.concurrent.atomic.AtomicInteger()
        try {
            val results = (1..200).map { value ->
                async(Dispatchers.Default) {
                    lane.execute("read") {
                        assertEquals(1, active.incrementAndGet())
                        yield()
                        active.decrementAndGet()
                        value
                    }
                }
            }.awaitAll()
            assertEquals((1..200).toList(), results)
        } finally {
            lane.close()
        }
    }
}
