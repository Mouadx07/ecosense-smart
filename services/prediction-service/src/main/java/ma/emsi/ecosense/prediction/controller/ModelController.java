package ma.emsi.ecosense.prediction.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ma.emsi.ecosense.prediction.dto.ModelInfo;
import ma.emsi.ecosense.prediction.service.ModelCatalogService;

@RestController
@RequestMapping("/api/models")
public class ModelController {

	private final ModelCatalogService catalog;

	public ModelController(ModelCatalogService catalog) {
		this.catalog = catalog;
	}

	@GetMapping
	public List<ModelInfo> list() {
		return catalog.list();
	}

}
