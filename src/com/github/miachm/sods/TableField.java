package com.github.miachm.sods;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;

class TableField implements Cloneable  {
    int num_repeated = 1;

    /** If two lists have the same items at every position, however they are split into runs. Missing ones equal filler. */
    static <T extends TableField> boolean sameItems(List<T> a, List<T> b, T filler, BiPredicate<T, T> same) {
        int indexA = 0;
        int indexB = 0;
        int leftA = 0;
        int leftB = 0;
        T itemA = filler;
        T itemB = filler;
        while (true) {
            while (leftA == 0) {
                itemA = indexA < a.size() ? a.get(indexA) : filler;
                leftA = indexA < a.size() ? itemA.num_repeated : Integer.MAX_VALUE;
                indexA++;
            }
            while (leftB == 0) {
                itemB = indexB < b.size() ? b.get(indexB) : filler;
                leftB = indexB < b.size() ? itemB.num_repeated : Integer.MAX_VALUE;
                indexB++;
            }
            if (itemA == filler && itemB == filler) {
                return true;
            }
            if (!same.test(itemA, itemB)) {
                return false;
            }
            int run = Math.min(leftA, leftB);
            leftA -= run;
            leftB -= run;
        }
    }

    /**
     * A hash that agrees with sameItems: the item at position p, from 0, has the weight 2p + 1.
     * The hash of a filler must be 0, as items that are not stored do not count.
     */
    static <T extends TableField> int hashItems(List<T> items, ToIntFunction<T> hash) {
        int result = 0;
        long start = 0;
        for (T item : items) {
            long end = start + item.num_repeated;
            long weight = end * end - start * start; // the sum of the weights from start to end - 1
            int itemHash = hash.applyAsInt(item);
            result += (int) weight * (itemHash ^ (itemHash >>> 16)); // mixed, so B1 and A2 differ
            start = end;
        }
        return result;
    }

    @Override
    public Object clone()
    {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new RuntimeException(e);
        }
    }
}
