package com.sumit.galla;

/** The sentence that is spoken. */
public final class Words {
    public static String line(String lang, long paise, String payer) {
        long r = paise / 100, p = paise % 100;
        String who = payer == null || payer.contains("@") || payer.matches(".*\\d{3,}.*") ? "" : payer.trim();
        if (who.equals(who.toUpperCase(java.util.Locale.ROOT)) && who.length() > 0) {   // "RAMESH PATIL" would be spelled out letter by letter
            StringBuilder b = new StringBuilder();
            for (String w : who.toLowerCase(java.util.Locale.ROOT).split("\\s+")) if (w.length() > 0) b.append(b.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            who = b.toString();
        }
        if (lang.equals("mr")) return (who.length() > 0 ? who + " यांच्याकडून " : "") + amt(r, p, "रुपये", "रुपया", "पैसे") + (r == 1 && p == 0 ? " मिळाला" : " मिळाले");
        if (lang.equals("hi")) return (who.length() > 0 ? who + " से " : "") + amt(r, p, "रुपये", "रुपया", "पैसे") + (r == 1 && p == 0 ? " प्राप्त हुआ" : " प्राप्त हुए");
        return "Received " + amt(r, p, "rupees", "rupee", "paise") + (who.length() > 0 ? " from " + who : "");
    }
    /** Spoken when the money left this phone's account, so silence is never a mystery. */
    public static String sent(String lang, long paise) {
        long r = paise / 100, p = paise % 100;
        if (lang.equals("mr")) return "तुमच्या खात्यातून " + amt(r, p, "रुपये", "रुपया", "पैसे") + " पाठवले";
        if (lang.equals("hi")) return "आपके खाते से " + amt(r, p, "रुपये", "रुपया", "पैसे") + " भेजे गए";
        return amt(r, p, "rupees", "rupee", "paise") + " sent from your account";
    }
    private static String amt(long r, long p, String many, String one, String paise) {
        String s = r > 0 || p == 0 ? r + " " + (r == 1 ? one : many) : "";
        return p > 0 ? (s.length() > 0 ? s + " " : "") + p + " " + paise : s;
    }
}
