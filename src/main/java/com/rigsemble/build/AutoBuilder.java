package com.rigsemble.build;

import com.rigsemble.catalog.Catalog;
import com.rigsemble.catalog.Category;
import com.rigsemble.catalog.Part;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Finds the best build by trying parts category by category, in catalog order. It gives up on a half-finished build as
 * soon as it has a conflict, costs too much or can't beat the best one so far, which keeps the search fast.
 */
public final class AutoBuilder {

    private final Compatibility compatibility = new Compatibility();

    /**
     * The compatible build within budget (total at most the budget) with the highest score for the purpose,
     * then the lowest price, then the earliest in catalog order. Empty if none exists.
     */
    public Optional<Build> find(Catalog catalog, PurposeProfile purpose, long budgetPkr) {
        return new Search(catalog, purpose, budgetPkr).run();
    }

    /** A PC to start from: the first part of each kind, or the cheapest build if those don't fit together. */
    public Optional<Build> suggest(Catalog catalog) {
        boolean hasEveryKind = Arrays.stream(Category.values()).noneMatch(kind -> catalog.parts(kind).isEmpty());
        return hasEveryKind && compatibility.isCompatible(Build.starter(catalog))
                ? Optional.of(Build.starter(catalog)) : cheapest(catalog);
    }

    /** The cheapest compatible build; the earliest in catalog order among equals. Empty if none exists. */
    public Optional<Build> cheapest(Catalog catalog) {
        return new Search(catalog, null, Long.MAX_VALUE).run();
    }

    private final class Search {

        private final List<List<Part>> options;
        /** The least that the categories from this one on can cost. */
        private final long[] cheapestRest;
        private final PurposeProfile purpose;
        private final long budgetPkr;
        private Build best;
        private int bestScore;

        Search(Catalog catalog, PurposeProfile purpose, long budgetPkr) {
            this.options = Arrays.stream(Category.values()).map(catalog::parts).toList();
            this.purpose = purpose;
            this.budgetPkr = budgetPkr;
            this.cheapestRest = new long[options.size() + 1];
            for (int i = options.size() - 1; i >= 0; i--) {
                cheapestRest[i] = cheapestRest[i + 1]
                        + options.get(i).stream().mapToLong(Part::pricePkr).min().orElse(0);
            }
        }

        Optional<Build> run() {
            if (options.stream().noneMatch(List::isEmpty)) {
                choose(0, Build.empty());
            }
            return Optional.ofNullable(best);
        }

        private void choose(int index, Build build) {
            if (index == options.size()) {
                best = build;
                bestScore = score(build);
                return;
            }
            long spent = build.totalPkr();
            for (Part part : options.get(index)) {
                long leastTotal = spent + part.pricePkr() + cheapestRest[index + 1];
                if (leastTotal > budgetPkr) {
                    continue;
                }
                Build next = build.with(part);
                if (!canWin(next, leastTotal) || compatibility.hasIssueWith(next, part.category())) {
                    continue;
                }
                OptionalLong rest = cheapestThatFits(next, index + 1);
                if (rest.isPresent() && next.totalPkr() + rest.getAsLong() <= budgetPkr
                        && canWin(next, next.totalPkr() + rest.getAsLong())) {
                    choose(index + 1, next);
                }
            }
        }

        /**
         * What the remaining parts cost at least, counting only those that fit with the chosen ones. Empty if a category
         * has none that fits. Looking ahead like this avoids trying thousands of builds that can't be finished.
         */
        private OptionalLong cheapestThatFits(Build build, int from) {
            long total = 0;
            for (int i = from; i < options.size(); i++) {
                long cheapest = Long.MAX_VALUE;
                for (Part part : options.get(i)) {
                    if (part.pricePkr() < cheapest && !compatibility.hasIssueWith(build.with(part), part.category())) {
                        cheapest = part.pricePkr();
                    }
                }
                if (cheapest == Long.MAX_VALUE) {
                    return OptionalLong.empty();
                }
                total += cheapest;
            }
            return OptionalLong.of(total);
        }

        /** Whether a build that will cost at least this much can still become the best one. */
        private boolean canWin(Build build, long leastTotal) {
            if (best == null || !scoreIsKnown(build)) {
                return true;
            }
            int score = score(build);
            return score > bestScore || (score == bestScore && leastTotal < best.totalPkr());
        }

        private boolean scoreIsKnown(Build build) {
            return purpose == null || PurposeProfile.canScore(build);
        }

        /** Without a purpose, every build scores the same and only the price counts. */
        private int score(Build build) {
            return purpose == null ? 0 : purpose.score(build);
        }
    }
}
