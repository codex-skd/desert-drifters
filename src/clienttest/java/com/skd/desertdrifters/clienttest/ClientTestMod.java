package com.skd.desertdrifters.clienttest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.nio.file.Path;

/**
 * Client test harness mod. It is completely idle unless the system property
 * {@code desert_drifters.clienttest.results} is set to an absolute results directory;
 * scripts/client-test.ps1 sets it when starting the unattended test client. Once the
 * title screen is ready, a daemon thread runs {@link ClientTestRunner}, which creates a
 * world, executes every test and shuts the client down by itself.
 */
@Mod(value = "desert_drifters_clienttest", dist = Dist.CLIENT)
public class ClientTestMod {

    private static boolean started;

    public ClientTestMod() {
        String resultsProperty = System.getProperty("desert_drifters.clienttest.results");
        if (resultsProperty == null || resultsProperty.isBlank()) {
            return;
        }

        Path resultsDir = Path.of(resultsProperty);
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) -> {
            if (started || !(event.getScreen() instanceof TitleScreen)) {
                return;
            }
            started = true;
            Thread testThread = new Thread(
                () -> new ClientTestRunner(new TestContext(Minecraft.getInstance(), resultsDir)).run(),
                "dd-clienttest");
            testThread.setDaemon(true);
            testThread.start();

            // Last resort if the launcher dies and the client hangs: never leave it running.
            Thread watchdog = new Thread(() -> {
                try {
                    Thread.sleep(15 * 60 * 1000L);
                } catch (InterruptedException e) {
                    return;
                }
                Runtime.getRuntime().halt(1);
            }, "dd-clienttest-watchdog");
            watchdog.setDaemon(true);
            watchdog.start();
        });
    }
}
