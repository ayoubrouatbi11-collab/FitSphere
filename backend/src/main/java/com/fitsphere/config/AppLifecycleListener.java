package com.fitsphere.config;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;

import java.util.logging.Logger;

/**
 * Application start/stop hooks (registered in web.xml).
 *
 * <p>On start: validates the database configuration (fails fast with a clear
 * message when a variable is missing) and optionally initialises the database.
 * On stop: closes pooled connections.</p>
 */
public class AppLifecycleListener implements ServletContextListener {

    private static final Logger LOG = Logger.getLogger(AppLifecycleListener.class.getName());

    @Override
    public void contextInitialized(ServletContextEvent event) {
        DatabaseConfig.load();
        LOG.info("FitSphere backend starting. Gym time zone: " + AppConfig.gymZone()
                + ", allowed origins: " + AppConfig.allowedOrigins());
        DatabaseInitializer.runIfEnabled();
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        DatabaseConnection.shutdown();
    }
}
