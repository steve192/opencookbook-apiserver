package com.sterul.opencookbookapiserver.services.diary;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sterul.opencookbookapiserver.entities.catalogue.CatalogueFood;
import com.sterul.opencookbookapiserver.entities.diary.UnbrandedFood;
import com.sterul.opencookbookapiserver.repositories.UnbrandedFoodRepository;
import com.sterul.opencookbookapiserver.services.catalogue.CatalogueFacts;
import com.sterul.opencookbookapiserver.services.catalogue.dataset.CatalogueDatasetReader;

/** The foods that are the same whoever sells them, so a scanned package says nothing new about them. */
@Service
public class UnbrandedFoods implements CatalogueFacts {

    static final String DATASET_FILE = "unbranded.json";

    private final UnbrandedFoodRepository repository;
    private final CatalogueDatasetReader dataset;

    public UnbrandedFoods(UnbrandedFoodRepository repository, CatalogueDatasetReader dataset) {
        this.repository = repository;
        this.dataset = dataset;
    }

    /** @return the ids of those of the bases that are */
    @Transactional(readOnly = true)
    public Set<Long> among(Collection<CatalogueFood> bases) {
        return repository.findIdsAmong(bases.stream().map(CatalogueFood::getId).toList());
    }

    @Override
    @Transactional
    public void apply(Map<String, CatalogueFood> foods, List<String> report) {
        repository.deleteAllInBatch();
        var shipped = dataset.read(DATASET_FILE, Dataset.class).foods();
        var rows = shipped.stream().filter(foods::containsKey).map(key -> new UnbrandedFood(foods.get(key))).toList();
        repository.saveAll(rows);
        report.add(CatalogueFacts.reportLine("unbranded foods", rows.size(), shipped.size()));
    }

    record Dataset(List<String> foods) {
    }
}
