package org.welisdoon.common.object;

import org.welisdoon.common.ObjectUtils;
import org.welisdoon.common.data.BaseCondition;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * @Classname PageIterator
 * @Description TODO
 * @Author Septem
 * @Date 19:38
 */
public class PageList<T> implements List<T> {
    final Map<Integer, List<T>> loaded = new HashMap<>();
    final Prepare<T> prepare;
    final BaseCondition.Page page;
    int size;

    public static class Prepare<T> {
        public Function<BaseCondition.Page, List<T>> queryFunction;
        public Supplier<Integer> countSupplier;
        public Predicate<Collection<?>> containPredicate;
    }

    public PageList(BaseCondition.Page page, Prepare<T> prepare) {
        this.page = page;
        this.prepare = prepare;
        this.size = prepare.countSupplier.get();
    }

    public PageList(Prepare<T> prepare) {
        this(new BaseCondition.Page(1, 100), prepare);
    }

    @Override
    public int size() {
        return size;
    }

    @Override
    public boolean isEmpty() {
        return size() == 0;
    }

    @Override
    public boolean contains(Object o) {
        return prepare.containPredicate.test(List.of(o));
    }

    @Override
    public Iterator<T> iterator() {
        return new PageIterator<>(this);
    }

    @Override
    public Object[] toArray() {
        return toArray(new Object[size]);
    }

    @Override
    public <T1> T1[] toArray(T1[] a) {
        if (a.length < size)
            a = (T1[]) java.lang.reflect.Array.newInstance(
                    a.getClass().getComponentType(), size);
        Iterator<T> tIterator = iterator();
        for (int i = 0; i < a.length && tIterator.hasNext(); i++) {
            a[i] = (T1) tIterator.next();
        }
        return a;

    }

    @Override
    public boolean add(T t) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean remove(Object o) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean containsAll(Collection<?> c) {
        return prepare.containPredicate.test(c);
    }

    @Override
    public boolean addAll(Collection<? extends T> c) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean addAll(int index, Collection<? extends T> c) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean removeAll(Collection<?> c) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean retainAll(Collection<?> c) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void clear() {

    }

    @Override
    public T get(int index) {
        checkElementIndex(index);
        if (index >= page.getStart() && index < page.getEnd()) {
            return getPageList(this.page).get((int) (index - page.getStart()));
        } else {
            page.setPage((index / page.getPageSize()) + 1);
            return getPageList(this.page).get(index);
        }
    }

    protected List<T> getPageList(BaseCondition.Page page) {
        return ObjectUtils.getMapValueOrNewSafe(loaded, page.getPage(), () -> {
            return prepare.queryFunction.apply(page);
        });
    }

    private String outOfBoundsMsg(int index) {
        return "Index: " + index + ", Size: " + size;
    }

    private void checkElementIndex(int index) {
        if (!isRange(index))
            throw new IndexOutOfBoundsException(outOfBoundsMsg(index));
    }

    public boolean isRange(int index) {
        if (index < 0) {
            return false;
        }
        if (index > size) {
            return false;
        }
        return true;
    }

    @Override
    public T set(int index, T element) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void add(int index, T element) {
        throw new UnsupportedOperationException();
    }

    @Override
    public T remove(int index) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int indexOf(Object o) {
        return 0;
    }

    @Override
    public int lastIndexOf(Object o) {
        return 0;
    }

    @Override
    public ListIterator<T> listIterator() {
        return listIterator(0);
    }

    @Override
    public ListIterator<T> listIterator(int index) {
        return new PageIterator<>(index, this);
    }

    @Override
    public List<T> subList(int fromIndex, int toIndex) {
        throw new UnsupportedOperationException();
    }

    public Spliterator<T> spliterator() {
        return Spliterators.spliteratorUnknownSize(iterator(), 0);
    }


    public Stream<T> stream() {
        return StreamSupport.stream(spliterator(), false);
    }

    public Stream<T> parallelStream() {
        return StreamSupport.stream(spliterator(), true);
    }

}
