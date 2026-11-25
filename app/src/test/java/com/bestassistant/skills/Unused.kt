package com.bestassistant.skills

/**
 * An instance of [T] made without running its constructor: it stands for a phone-side
 * collaborator (a Context, the media session, the location) that the test never reaches, so a
 * skill can be built off the phone. Using it fails, as Android's classes do in unit tests.
 */
inline fun <reified T : Any> unused(): T = allocate(T::class.java) as T

/** What Objenesis does for mocking libraries: an object of [type], its fields left at their defaults. */
fun allocate(type: Class<*>): Any = checkNotNull(allocateInstance.invoke(unsafe, type))

private val unsafeClass = Class.forName("sun.misc.Unsafe")
private val unsafe: Any = checkNotNull(unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null))
private val allocateInstance = unsafeClass.getMethod("allocateInstance", Class::class.java)
