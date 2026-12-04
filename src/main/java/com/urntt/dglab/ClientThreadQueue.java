package com.urntt.dglab;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;

/**
 * Runs tasks on the client thread, one after another in submission order, at the start of the next client tick.
 *
 * <p>Unlike {@code Minecraft.addScheduledTask}, it always queues, even on the client thread, so a task submitted while
 * the submitter holds a lock runs later, outside that lock. It also never blocks: {@code addScheduledTask} locks the
 * task queue, which the client thread holds while it runs tasks, so it could stall a network thread.
 */
public final class ClientThreadQueue implements Executor {
	private final Queue<Runnable> tasks = new ConcurrentLinkedQueue<>();

	@Override
	public void execute(final Runnable task) {
		this.tasks.add(task);
	}

	/** Runs every queued task, including tasks those tasks queue. Called on the client thread. */
	void runAll() {
		Runnable task;
		while ((task = this.tasks.poll()) != null) {
			task.run();
		}
	}
}
