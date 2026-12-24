package com.sterul.opencookbookapiserver.services.catalogue.matching;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.apache.lucene.analysis.core.WhitespaceAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.Field;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.document.TextField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.BoostQuery;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.Query;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.store.ByteBuffersDirectory;

/**
 * One language's vocabulary and in-memory Lucene index over its catalogue names. It reads typed text as that
 * language only, so words of other languages cannot drop or explain it, and only its loanword languages split its
 * compounds; it only finds candidates.
 */
final class LanguageIndex {

    private static final String ENTRY = "entry";
    private static final String STEMS = "stems";
    private static final String GRAMS = "grams";
    private static final float STEM_BOOST = 3;
    private static final float PART_BOOST = 2;
    private static final float GRAM_BOOST = 0.3f;
    private static final int MOST_GRAMS_PER_WORD = 24;

    record Entry(MatchableFood food, AnalyzedName name) {
    }

    private final String language;
    private final NameAnalyzer analyzer;
    private final List<Entry> entries;
    private final IndexSearcher searcher;

    private LanguageIndex(String language, NameAnalyzer analyzer, List<Entry> entries) {
        this.language = language;
        this.analyzer = analyzer;
        this.entries = List.copyOf(entries);
        this.searcher = index(this.entries);
    }

    static LanguageIndex build(Vocabulary vocabulary, List<Vocabulary> loans, Predicate<String> foodWord,
            Collection<MatchableFood> foods) {
        var analyzer = new NameAnalyzer(vocabulary, loans, foodWord);
        var language = vocabulary.language();
        var entries = foods.stream()
                .flatMap(food -> food.names().stream()
                        .filter(name -> name.language().equals(language))
                        .map(name -> new Entry(food, analyzer.catalogued(name.name()))))
                .filter(entry -> !entry.name().words().isEmpty())
                .toList();
        return new LanguageIndex(language, analyzer, entries);
    }

    String language() {
        return language;
    }

    NameAnalyzer analyzer() {
        return analyzer;
    }

    List<Entry> search(AnalyzedName typed, int limit) {
        var query = new BooleanQuery.Builder();
        for (var word : typed.words()) {
            word.stems().forEach(stem -> query.add(boosted(STEMS, stem, STEM_BOOST), BooleanClause.Occur.SHOULD));
            word.parts().stream().filter(AnalyzedWord.Part::needsExplaining).flatMap(part -> part.stems().stream())
                    .forEach(stem -> query.add(boosted(STEMS, stem, PART_BOOST), BooleanClause.Occur.SHOULD));
            TextAnalysis.grams(word.text()).stream().distinct().limit(MOST_GRAMS_PER_WORD)
                    .forEach(gram -> query.add(boosted(GRAMS, gram, GRAM_BOOST), BooleanClause.Occur.SHOULD));
        }
        try {
            var stored = searcher.storedFields();
            var hits = new ArrayList<Entry>();
            for (var hit : searcher.search(query.build(), limit).scoreDocs) {
                hits.add(entries.get(stored.document(hit.doc).getField(ENTRY).numericValue().intValue()));
            }
            return hits;
        } catch (IOException impossible) {
            throw new UncheckedIOException("The catalogue index lives in memory", impossible);
        }
    }

    private static IndexSearcher index(List<Entry> entries) {
        var directory = new ByteBuffersDirectory();
        try (var writer = new IndexWriter(directory, new IndexWriterConfig(new WhitespaceAnalyzer()))) {
            for (var position = 0; position < entries.size(); position++) {
                var name = entries.get(position).name();
                var words = name.words();
                var document = new Document();
                document.add(new StoredField(ENTRY, position));
                document.add(new TextField(STEMS, String.join(" ", Stream.concat(words.stream(), name.qualifiers().stream())
                        .flatMap(word -> Stream.concat(word.stems().stream(),
                                word.parts().stream().flatMap(part -> part.stems().stream())))
                        .toList()), Field.Store.NO));
                document.add(new TextField(GRAMS, String.join(" ", words.stream()
                        .flatMap(word -> TextAnalysis.grams(word.text()).stream())
                        .toList()), Field.Store.NO));
                writer.addDocument(document);
            }
            writer.commit();
            return new IndexSearcher(DirectoryReader.open(directory));
        } catch (IOException impossible) {
            throw new UncheckedIOException("The catalogue index lives in memory", impossible);
        }
    }

    private static Query boosted(String field, String term, float boost) {
        return new BoostQuery(new TermQuery(new Term(field, term)), boost);
    }
}
