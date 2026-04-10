/*
 * EN: Helper formatter for track provenance/source badges in HUD/debug views.
 * 中文：航迹来源徽标（provenance）格式化工具，供 HUD/调试视图复用。
 */
package airbattle.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class TrackDebugView {
    private TrackDebugView() {}

    static String sourceSummary(Set<SourceType> sourceTypes) {
        if (sourceTypes == null || sourceTypes.isEmpty()) {
            return "UNK";
        }
        List<String> labels = new ArrayList<>();
        if (sourceTypes.contains(SourceType.RADAR)) {
            labels.add("RDR");
        }
        if (sourceTypes.contains(SourceType.PASSIVE_RF)) {
            labels.add("PRF");
        }
        if (sourceTypes.contains(SourceType.IRST)) {
            labels.add("IRST");
        }
        if (sourceTypes.contains(SourceType.VISUAL)) {
            labels.add("VIS");
        }
        if (sourceTypes.contains(SourceType.REMOTE)) {
            labels.add("RMT");
        }
        if (labels.isEmpty()) {
            return "UNK";
        }
        return String.join("+", labels);
    }
}
