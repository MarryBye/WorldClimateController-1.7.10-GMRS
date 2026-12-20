package com.marrybye.worldclimatecontroller.common;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.apache.logging.log4j.Level;

import com.marrybye.worldclimatecontroller.WorldClimateController;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** Runs work on the server thread for network handlers invoked on the Netty thread. */
public final class WccServerTasks {

    private static final Queue<Runnable> QUEUE = new ConcurrentLinkedQueue<Runnable>();
    private static final int MAX_PER_TICK = 64;
    private static boolean initialized;

    private WccServerTasks() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        FMLCommonHandler.instance()
            .bus()
            .register(new Handler());
    }

    public static void schedule(Runnable task) {
        if (task != null) {
            QUEUE.add(task);
        }
    }

    public static void clear() {
        QUEUE.clear();
    }

    private static void drain() {
        for (int i = 0; i < MAX_PER_TICK; i++) {
            Runnable task = QUEUE.poll();
            if (task == null) {
                return;
            }
            try {
                task.run();
            } catch (Throwable throwable) {
                WorldClimateController.LOG.log(Level.ERROR, "Scheduled WCC task failed", throwable);
            }
        }
    }

    public static final class Handler {

        @SubscribeEvent
        public void onServerTick(TickEvent.ServerTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                drain();
            }
        }
    }
}
