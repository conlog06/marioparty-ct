package de.crafterteam.marioparty.game;

public enum GameState {
    WAITING, COUNTDOWN, BUILDING, BOARD, MINIGAME, ENDING;

    public boolean lobby() {
        return this == WAITING || this == COUNTDOWN;
    }
}
