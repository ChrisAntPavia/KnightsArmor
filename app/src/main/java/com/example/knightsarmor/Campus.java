package com.example.knightsarmor;

// UCF main campus. Reports must be pinned inside this box; server/reports.py checks the same box.
final class Campus {
    static final double SOUTH = 28.590, NORTH = 28.615, WEST = -81.212, EAST = -81.185;

    private Campus() {
    }

    static boolean contains(double latitude, double longitude) {
        return latitude >= SOUTH && latitude <= NORTH && longitude >= WEST && longitude <= EAST;
    }
}
