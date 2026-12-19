package org.r10r.ninjax.core.server;

/**
 * The logo both servers print when they start.
 */
public final class NinjaLogo {

    private static final String LOGO = """
                  _______  .___ _______        ____.  _____  ____  ___
                  \\      \\ |   |\\      \\      |    | /  _  \\ \\   \\/  /
                  /   |   \\|   |/   |   \\     |    |/  /_\\  \\ \\     /
                 /    |    \\   /    |    \\/\\__|    /    |    \\/     \\
                 \\____|__  /___\\____|__  /\\________\\____|__  /___/\\  \\
                         \\/            \\/                  \\/      \\_/
            """;

    private NinjaLogo() {
    }

    public static void print() {
        System.out.println(LOGO);
    }
}
