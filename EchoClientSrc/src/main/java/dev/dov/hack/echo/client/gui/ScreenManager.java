package dev.dov.hack.echo.client.gui;

import dev.dov.hack.echo.client.EchoClient;
import dev.dov.hack.echo.client.MinecraftAccess;
import dev.dov.hack.echo.client.settings.Setting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

public class ScreenManager implements MinecraftAccess {
    
    public static Setting focusedSetting = null;

    private DashboardScreen dashboardScreen;
    private MobileDashboardScreen mobileScreen;

    
    public void initialize() {
        mobileScreen = new MobileDashboardScreen();
    }

    
    public void open() {
        if (EchoClient.eventsDisabled) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        if (mobileScreen == null) {
            mobileScreen = new MobileDashboardScreen();
        }
        client.setScreen(customRendererAvailable() ? dashboardScreen() : mobileScreen);
    }

    
    private Screen dashboardScreen() {
        if (dashboardScreen == null) {
            try {
                dashboardScreen = new DashboardScreen();
            } catch (Throwable dashboardUnavailable) {
                EchoClient.LOGGER.warn("Echo dashboard unavailable; using the mobile-safe menu", dashboardUnavailable);
                return mobileScreen;
            }
        }
        return dashboardScreen;
    }

    
    private static boolean customRendererAvailable() {
        try {
            return EchoClient.ensureRenderResources();
        } catch (Throwable rendererUnavailable) {
            EchoClient.LOGGER.warn("Echo dashboard renderer unavailable; opening the mobile-safe menu", rendererUnavailable);
            return false;
        }
    }

    
    public boolean isOpen() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return false;
        }
        return (dashboardScreen != null && client.currentScreen == dashboardScreen)
                || (mobileScreen != null && client.currentScreen == mobileScreen);
    }

    
    public void close() {
        focusedSetting = null;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            client.setScreen(null);
        }
    }

    
    public void destroy() {
        close();
        dashboardScreen = null;
        mobileScreen = null;
    }
}
