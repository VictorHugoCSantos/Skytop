package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.bazaar.OrderDetector;
import dev.heartbrokxn.skytop.core.bazaar.OrderEvent;
import dev.heartbrokxn.skytop.core.bazaar.OrderPatterns;
import dev.heartbrokxn.skytop.core.bazaar.SampleRecorder;
import dev.heartbrokxn.skytop.core.event.Events;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;

import java.util.List;
import java.util.Optional;

/**
 * Automatic Bazaar order detection from chat. It only recognises message formats that were verified against
 * real game output ({@link OrderPatterns}); that list is currently empty, so detection is INACTIVE and this
 * module reports so. The optional sample recorder (off by default) collects real Bazaar chat lines locally so
 * formats can be verified and added.
 */
public final class BazaarOrderModule extends Module {

    public final BooleanSetting recordSamples = setting(new BooleanSetting("recordSamples", "Record Bazaar chat samples",
            "Save chat lines that mention the Bazaar to a small local file (never sent anywhere) so message "
                    + "formats can be verified. Off by default.", false));

    private OrderDetector detector = new OrderDetector(OrderPatterns.verified());
    private SampleRecorder recorder;
    private volatile OrderEvent last;

    public BazaarOrderModule() {
        super("bazaarorders", "Bazaar order detection",
                "Detects Bazaar orders from chat. Inactive until verified message formats exist.",
                Category.SKYBLOCK, false);
    }

    @Override
    protected void onEnable() {
        detector = new OrderDetector(OrderPatterns.verified());
        recorder = new SampleRecorder(ctx().cache());
        listen(Events.ChatEvent.class, e -> {
            if (e.overlay() || !shouldAct()) {
                return;
            }
            handle(e.text());
        });
    }

    /** Package-visible so tests can feed lines directly. */
    void handle(String line) {
        if (recordSamples.on() && recorder != null) {
            recorder.offer(line);
        }
        detector.detect(line).ifPresent(ev -> last = ev);
    }

    /** Replaces the verified patterns; used by tests only. */
    void useDetector(OrderDetector d) {
        detector = d;
    }

    public boolean detectionActive() {
        return detector.active();
    }

    public Optional<OrderEvent> lastEvent() {
        return Optional.ofNullable(last);
    }

    public List<String> samples() {
        return recorder == null ? List.of() : recorder.lines();
    }

    public void clearSamples() {
        if (recorder != null) {
            recorder.clear();
        }
    }

    public String statusLine() {
        if (!detector.active()) {
            return "Inactive: no verified Bazaar message formats yet." + (recordSamples.on()
                    ? " Recording samples: " + samples().size() + " lines." : "");
        }
        return "Active with " + detector.patternCount() + " verified formats.";
    }
}
