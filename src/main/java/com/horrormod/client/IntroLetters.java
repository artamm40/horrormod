package com.horrormod.client;

/** Made with the pictures: where every letter of the intro lies and belongs. */
final class IntroLetters {
    static final int ATLAS_W = 2048, ATLAS_H = 518, WIDTH = 1784, JOINED = 876, MIDDLE = 175;
    /** place in the name, then u, v, w, h, x, y, x once joined, turn among the kept (-1: falls away) */
    static final int[][] LETTERS = {
            {0, 0, 0, 307, 239, -40, 34, -40, 0},
            {1, 309, 0, 193, 266, 168, 8, 168, -1},
            {2, 504, 0, 168, 184, 280, 91, 168, 1},
            {3, 674, 0, 198, 183, 370, 91, 240, 2},
            {5, 874, 0, 157, 199, 546, 76, 546, -1},
            {6, 1033, 0, 193, 266, 621, 8, 621, -1},
            {7, 1228, 0, 168, 184, 734, 91, 734, -1},
            {9, 1398, 0, 237, 239, 882, 33, 358, 3},
            {10, 1637, 0, 210, 250, 1021, 92, 1021, -1},
            {11, 1849, 0, 142, 235, 1152, 39, 514, 4},
            {12, 0, 268, 198, 183, 1213, 91, 1213, -1},
            {13, 200, 268, 193, 250, 1318, 92, 1318, -1},
            {15, 395, 268, 238, 244, 1484, 31, 576, 5},
            {16, 635, 268, 181, 184, 1642, 91, 734, 6}};
}
