package com.bestflowers;

/** Textos según el idioma con el que se compiló el mod (es o en). */
public class Textos {
    public static final boolean ES = leer();

    private static boolean leer() {
        try (var in = Textos.class.getResourceAsStream("/idioma.txt")) {
            return in == null || !new String(in.readAllBytes()).trim().equals("en");
        } catch (Exception e) {
            return true;
        }
    }

    public static String t(String es, String en) { return ES ? es : en; }

    public static final String[] FRASES = ES
            ? new String[]{"hola", "me invitas a tu casa?", "estás ahí?", "te puedo ver",
                "hace frío acá afuera", "puedo pasar?", "abre la puerta", "qué linda casa", "eres jere?"}
            : new String[]{"hello", "will you invite me into your house?", "are you there?", "i can see you",
                "it's cold out here", "can i come in?", "open the door", "nice house", "are you jere?"};
}
