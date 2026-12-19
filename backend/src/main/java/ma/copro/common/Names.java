package ma.copro.common;

public final class Names {

    private Names() {
    }

    public static String full(String prenom, String nom) {
        String p = prenom == null ? "" : prenom.trim();
        String n = nom == null ? "" : nom.trim();
        return (p + " " + n).trim();
    }
}
