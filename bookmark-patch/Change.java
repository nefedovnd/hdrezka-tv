package quick;

/** Kotlin suspend ABI for the unmodified repository in HDrezka TV 1.4.0. */
public final class Change extends s5.i implements C5.n {
    private final Shelf shelf;
    private final int movie;
    private int step;
    private boolean changed;

    private Change(Shelf shelf, int id, q5.c continuation) {
        super(2, continuation);
        this.shelf = shelf;
        this.movie = id;
    }

    static void start(Shelf shelf, int movie) {
        X6.A.x(androidx.lifecycle.N.i(shelf.vm), null, null, new Change(shelf, movie, null), 3);
    }

    public q5.c t(Object scope, q5.c continuation) {
        return new Change(shelf, movie, continuation);
    }

    public Object o(Object scope, Object continuation) {
        return ((Change)t(scope, (q5.c)continuation)).y(m5.B.a);
    }

    // Read the current source once. Collecting future updates would toggle the same bookmark again.
    public Object y(Object value) {
        T8.s vm = shelf.vm;
        Object suspended = r5.a.k;
        try {
            switch (step) {
                case 0:
                    m5.a.f(value);
                    step = 1;
                    value = a7.c0.n(vm.c.f, this);
                    if (value == suspended) return suspended;
                case 1:
                    m5.a.f(value);
                    if (!shelf.current()) break;
                    step = 2;
                    value = vm.b.b(movie, (String)value, shelf.folder.b, this);
                    if (value == suspended) return suspended;
                case 2:
                    if (value instanceof m5.o) {
                        m5.a.f(value);
                        value = ((m5.o)value).k;
                    }
                    changed = Boolean.TRUE.equals(value);
                    // Refresh counts and items even on an ambiguous transport failure. Never retry a toggle.
                    step = 3;
                    value = vm.j(this);
                    if (value == suspended) return suspended;
                case 3:
                    m5.a.f(value);
                    step = 4;
                    value = vm.i(this);
                    if (value == suspended) return suspended;
                case 4:
                    m5.a.f(value);
                    break;
                default: return m5.B.a;
            }
        } catch (java.util.concurrent.CancellationException cancelled) {
            shelf.state.busy = false;
            throw cancelled;
        } catch (Exception failure) {
            // Do not display network error text containing URLs or account data.
        }
        step = 5;
        shelf.finish(movie, changed);
        return m5.B.a;
    }
}
