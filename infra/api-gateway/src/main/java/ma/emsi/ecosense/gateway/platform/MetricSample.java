package ma.emsi.ecosense.gateway.platform;

import java.util.Map;

record MetricSample(Map<String, String> labels, double value) {

	String label(String name) {
		return labels.get(name);
	}

}
