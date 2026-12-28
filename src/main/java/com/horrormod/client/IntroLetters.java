package com.horrormod.client;

/** Made with the pictures: where every letter of the intro lies and belongs. */
final class IntroLetters {
    static final int ATLAS_W = 2048, ATLAS_H = 631, WIDTH = 1622, JOINED = 983, MIDDLE = 144;
    /** place in the name, then u, v, w, h, x, y, x once joined, turn among the kept (-1: falls away) */
    static final int[][] LETTERS = {
            {0, 0, 0, 392, 284, -38, -25, -38, 0},
            {1, 394, 0, 171, 211, 268, 21, 268, -1},
            {2, 567, 0, 144, 152, 360, 79, 277, 1},
            {3, 713, 0, 172, 148, 410, 84, 328, 2},
            {5, 887, 0, 133, 191, 543, 40, 543, -1},
            {6, 1022, 0, 171, 211, 581, 21, 581, -1},
            {7, 1195, 0, 144, 152, 667, 79, 667, -1},
            {9, 1341, 0, 313, 260, 765, -20, 421, 3},
            {10, 1656, 0, 213, 222, 966, 82, 966, -1},
            {11, 1871, 0, 125, 180, 1100, 50, 662, 4},
            {12, 0, 286, 172, 148, 1132, 84, 1132, -1},
            {13, 174, 286, 201, 225, 1193, 79, 1193, -1},
            {15, 377, 286, 263, 345, 1338, -28, 699, 5},
            {16, 642, 286, 163, 149, 1510, 81, 872, 6}};
}
