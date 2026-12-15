package com.abovethememe.core.conceptknife;

/** A closed grammar shared by clipboard, local library and validation tests.
 * Never serialize an editor row, a display name, an item or a world object. */
public record RoutePattern(String kind,int bits) {
    public boolean valid() {
        return switch(kind) {
            case "mix" -> new ActionSettings(bits).valid(false);
            case "tool","push","pull" -> new ActionSettings(bits).valid(!kind.equals("tool"));
            case "power" -> new PowerOptions(bits).valid();
            case "vertical","radial","heal","harm","knockback","motion","wear" -> bits==0 || bits==1;
            case "landing","blockedge","recipient" -> bits>=0 && bits<=5;
            case "link" -> bits>=0 && bits<4;
            case "chance" -> BatchPlan.valid(bits);
            default -> false;
        };
    }
    public String code() {
        if (!valid()) throw new IllegalArgumentException("Unknown pattern");
        return "ATM1/"+kind+"/"+bits;
    }
    public static RoutePattern parse(String text) {
        if (text==null || text.length()>48) return null;
        String[] fields=text.strip().split("/",-1);
        if (fields.length!=3 || !fields[0].equals("ATM1")) return null;
        try {
            var p=new RoutePattern(fields[1],Integer.parseInt(fields[2]));
            return p.valid() && p.code().equals(text.strip()) ? p : null;
        } catch (NumberFormatException e) { return null; }
    }
}
