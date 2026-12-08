package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.settings.IntSetting;
import dev.heartbrokxn.skytop.core.skyblock.MayorData;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Current mayor, minister and open election, from the public election endpoint. */
public final class MayorModule extends FeedModule<MayorData> {

    public static final String ENDPOINT = "https://api.hypixel.net/v2/resources/skyblock/election";

    public final IntSetting refreshMinutes = setting(new IntSetting("refreshMinutes", "Refresh interval",
            "How old the saved election data may get before it is downloaded again.", 60, 15, 720, 15, "min"));

    public MayorModule() {
        super("mayor", "Mayor dashboard", "Shows the current mayor, minister and election.", Category.SKYBLOCK);
    }

    @Override protected String cacheName() { return "skyblock-election"; }
    @Override protected String endpoint() { return ENDPOINT; }
    @Override protected MayorData parse(String text) { return MayorData.parse(text); }
    @Override protected int refreshMinutes() { return refreshMinutes.value(); }
    @Override protected int maxBytes() { return 512 * 1024; }

    /** Text lines for commands and the dashboard; only what the data contains. */
    public List<String> lines() {
        MayorData d = value().orElse(null);
        if (d == null) {
            return List.of(status().message());
        }
        List<String> out = new ArrayList<>();
        out.add("Mayor: " + d.mayor().name() + perks(d.mayor()));
        if (d.minister() != null) {
            out.add("Minister: " + d.minister().name() + perks(d.minister()));
        }
        if (d.hasElection()) {
            out.add("Election for year " + d.electionYear() + ":");
            long total = d.totalVotes();
            for (MayorData.Person c : d.candidates()) {
                String share = total > 0 ? String.format(Locale.ROOT, " (%.1f%%)", c.votes() * 100.0 / total) : "";
                out.add(" - " + c.name() + ": " + c.votes() + " votes" + share);
            }
        } else {
            out.add("No election is open right now.");
        }
        return out;
    }

    private static String perks(MayorData.Person p) {
        if (p.perks().isEmpty()) {
            return "";
        }
        List<String> names = new ArrayList<>();
        for (MayorData.Perk k : p.perks()) {
            names.add(k.name());
        }
        return " (" + String.join(", ", names) + ")";
    }
}
