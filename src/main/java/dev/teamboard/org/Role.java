package dev.teamboard.org;

public enum Role {
    VIEWER(1),
    MEMBER(2),
    ADMIN(3),
    OWNER(4);

    private final int rank;

    Role(int rank) {
        this.rank = rank;
    }

    public boolean isAtLeast(Role required) {
        return this.rank >= required.rank;
    }
}
