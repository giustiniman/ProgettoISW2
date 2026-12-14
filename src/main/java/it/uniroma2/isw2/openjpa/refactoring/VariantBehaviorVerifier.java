package it.uniroma2.isw2.openjpa.refactoring;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

@SuppressWarnings("java:S112")
final class VariantBehaviorVerifier {

    private static final String NOT_RUN = "NOT_RUN";
    private static final String DELEGATING_BROKER = "DelegatingBroker";
    private static final String JPA_PROPERTIES = "JPAProperties";
    private static final String CLOSE = "close";
    private static final String EQUALS = "equals";
    private static final String IS_VALID_KEY = "isValidKey";
    private static final String ADD_LIFECYCLE_LISTENER = "addLifecycleListener";
    private static final String PROPERTY = "property";

    TestOutcome run(Path classesDirectory, Path snapshotWorktree, String simpleName, int variant) {
        if (!simpleName.equals(DELEGATING_BROKER) && !simpleName.equals(JPA_PROPERTIES)
                && !simpleName.equals("ObjectValue")) {
            return new TestOutcome(NOT_RUN, NOT_RUN, NOT_RUN, 0,
                    "Nessuna suite di test specifica disponibile per " + simpleName);
        }
        try (SelectedClassLoader loader = new SelectedClassLoader(
                classpath(classesDirectory, snapshotWorktree),
                getClass().getClassLoader(), qualifiedName(simpleName))) {
            Class<?> selected = loader.loadClass(qualifiedName(simpleName));
            int blackBox = variant >= 2 ? runBlackBox(selected, simpleName) : 0;
            int controlFlow = variant >= 3 ? runControlFlow(selected, simpleName) : 0;
            int mutation = variant >= 4 ? runMutationOriented(selected, simpleName) : 0;
            return new TestOutcome(status(variant >= 2), status(variant >= 3),
                    status(variant >= 4), blackBox + controlFlow + mutation, "");
        } catch (Exception | LinkageError error) {
            String message = error.getMessage() == null ? error.getClass().getSimpleName()
                    : error.getClass().getSimpleName() + ": " + error.getMessage();
            return new TestOutcome(variant >= 2 ? "FAIL" : NOT_RUN,
                    variant >= 3 ? "FAIL" : NOT_RUN,
                    variant >= 4 ? "FAIL" : NOT_RUN, 0, message);
        }
    }

    private static URL[] classpath(Path classesDirectory, Path snapshotWorktree) throws Exception {
        List<URL> urls = new ArrayList<>();
        urls.add(classesDirectory.toUri().toURL());
        try (var stream = Files.walk(snapshotWorktree)) {
            for (Path path : stream.filter(Files::isDirectory)
                    .filter(path -> path.endsWith(Path.of("target", "classes"))
                            || path.endsWith(Path.of("target", "test-classes"))).toList()) {
                urls.add(path.toUri().toURL());
            }
        }
        return urls.toArray(URL[]::new);
    }

    private static int runBlackBox(Class<?> selected, String simpleName) throws Exception {
        if (simpleName.equals(DELEGATING_BROKER)) return brokerBlackBox(selected);
        if (simpleName.equals(JPA_PROPERTIES)) return jpaPropertiesBlackBox(selected);
        return objectValueBlackBox(selected);
    }

    private static int runControlFlow(Class<?> selected, String simpleName) throws Exception {
        if (simpleName.equals(DELEGATING_BROKER)) return brokerControlFlow(selected);
        if (simpleName.equals(JPA_PROPERTIES)) return jpaPropertiesControlFlow(selected);
        return objectValueControlFlow(selected);
    }

    private static int runMutationOriented(Class<?> selected, String simpleName) throws Exception {
        if (simpleName.equals(DELEGATING_BROKER)) return brokerMutationOriented(selected);
        if (simpleName.equals(JPA_PROPERTIES)) return jpaPropertiesMutationOriented(selected);
        return objectValueMutationOriented(selected);
    }

    private static int jpaPropertiesBlackBox(Class<?> selected) throws Exception {
        check((Boolean) invoke(selected, null, IS_VALID_KEY,
                new Class<?>[]{String.class}, "javax.persistence.jdbc.url"),
                "Una chiave JPA valida deve essere riconosciuta");
        check(!(Boolean) invoke(selected, null, IS_VALID_KEY,
                new Class<?>[]{String.class}, "openjpa.jdbc.url"),
                "Una chiave senza prefisso JPA non deve essere riconosciuta");
        check("JdbcUrl".equals(invoke(selected, null, "getBeanProperty",
                new Class<?>[]{String.class}, "javax.persistence.jdbc.url")),
                "Il nome bean non viene ricavato correttamente");
        return 3;
    }

    private static int jpaPropertiesControlFlow(Class<?> selected) throws Exception {
        RuntimeException invalid = expectRuntime(() -> invoke(selected, null,
                "getBeanProperty", new Class<?>[]{String.class}, "openjpa.jdbc.url"));
        check(invalid instanceof IllegalArgumentException,
                "Una chiave non JPA deve produrre IllegalArgumentException");
        check(invoke(selected, null, "convertToUserValue",
                new Class<?>[]{String.class, Object.class}, "javax.persistence.x", (Object) null) == null,
                "Un valore null deve restare null");
        return 2;
    }

    private static int jpaPropertiesMutationOriented(Class<?> selected) throws Exception {
        check((Boolean) invoke(selected, null, IS_VALID_KEY,
                new Class<?>[]{String.class}, "javax.persistence."),
                "Il prefisso JPA deve essere sufficiente per validare la chiave");
        return 1;
    }

    private static int brokerBlackBox(Class<?> selected) throws Exception {
        BrokerFixture fixture = brokerFixture(selected, true);
        check(invoke(selected, fixture.wrapper(), "getDelegate") == fixture.delegate(),
                "getDelegate non restituisce il delegate diretto");
        check(Boolean.TRUE.equals(invoke(selected, fixture.wrapper(), "getMultithreaded")),
                "getMultithreaded non delega il valore");
        invoke(selected, fixture.wrapper(), "setMultithreaded",
                new Class<?>[]{boolean.class}, false);
        check(fixture.calls().getOrDefault("setMultithreaded", 0) == 1,
                "setMultithreaded non viene delegato una sola volta");
        RuntimeException translated = expectRuntime(() ->
                invoke(selected, fixture.wrapper(), CLOSE));
        check(translated instanceof IllegalArgumentException
                        && "translated".equals(translated.getMessage()),
                "La RuntimeException del delegate non viene tradotta");
        return 4;
    }

    private static int brokerControlFlow(Class<?> selected) throws Exception {
        BrokerFixture direct = brokerFixture(selected, false);
        Object nested = selected.getConstructor(
                        Class.forName("org.apache.openjpa.kernel.Broker"))
                .newInstance(direct.wrapper());
        check(invoke(selected, nested, "getInnermostDelegate") == direct.delegate(),
                "Il ramo con delegate annidato non raggiunge il broker nativo");
        check((Boolean) invoke(selected, direct.wrapper(), EQUALS,
                new Class<?>[]{Object.class}, direct.wrapper()), "equals deve essere riflessivo");
        check((Boolean) invoke(selected, direct.wrapper(), EQUALS,
                new Class<?>[]{Object.class}, nested), "equals non scarta il wrapper annidato");
        check(!(Boolean) invoke(selected, direct.wrapper(), EQUALS,
                new Class<?>[]{Object.class}, new Object()), "equals accetta un oggetto estraneo");
        RuntimeException original = expectRuntime(() ->
                invoke(selected, direct.wrapper(), CLOSE));
        check(original instanceof IllegalStateException
                        && "delegate".equals(original.getMessage()),
                "Senza translator l'eccezione originale deve essere preservata");
        return 4;
    }

    private static int brokerMutationOriented(Class<?> selected) throws Exception {
        BrokerFixture fixture = brokerFixture(selected, false);
        Object listener = new Object();
        Class<?>[] classes = {String.class, Integer.class};
        invoke(selected, fixture.wrapper(), ADD_LIFECYCLE_LISTENER,
                new Class<?>[]{Object.class, Class[].class}, listener, classes);
        check(fixture.lastArguments().get(ADD_LIFECYCLE_LISTENER)[0] == listener,
                "Il listener non viene inoltrato");
        check(fixture.lastArguments().get(ADD_LIFECYCLE_LISTENER)[1] == classes,
                "L'array varargs non viene inoltrato senza modifiche");
        check((Integer) invoke(selected, fixture.wrapper(), "hashCode") == 37,
                "hashCode non usa il broker nativo");
        return 3;
    }

    private static int objectValueBlackBox(Class<?> selected) throws Exception {
        Object value = selected.getConstructor(String.class).newInstance(PROPERTY);
        Object marker = new Object();
        invoke(selected, value, "set", new Class<?>[]{Object.class}, marker);
        check(invoke(selected, value, "get") == marker, "set/get non conserva il valore");
        check(invoke(selected, value, "getValueType") == Object.class,
                "getValueType deve restituire Object.class");
        RuntimeException instantiate = expectRuntime(() -> invoke(selected, value, "instantiate",
                new Class<?>[]{Class.class,
                        Class.forName("org.apache.openjpa.lib.conf.Configuration"), boolean.class},
                String.class, null, true));
        check(instantiate instanceof UnsupportedOperationException,
                "instantiate deve restare non supportato");
        return 3;
    }

    private static int objectValueControlFlow(Class<?> selected) throws Exception {
        Object value = selected.getConstructor(String.class).newInstance(PROPERTY);
        Method setInternal = selected.getDeclaredMethod("setInternalString", String.class);
        setInternal.setAccessible(true);
        setInternal.invoke(value, (Object) null);
        check(invoke(selected, value, "get") == null,
                "Il ramo setInternalString(null) deve azzerare il valore");
        RuntimeException invalid = expectRuntime(() -> setInternal.invoke(value, "invalid"));
        check(invalid instanceof IllegalArgumentException,
                "Il ramo non-null deve rifiutare la stringa");
        return 2;
    }

    private static int objectValueMutationOriented(Class<?> selected) throws Exception {
        Object value = selected.getConstructor(String.class).newInstance(PROPERTY);
        Object marker = new Object();
        invoke(selected, value, "set", new Class<?>[]{Object.class, boolean.class}, marker, true);
        check(invoke(selected, value, "get") == marker,
                "Il flag derived non deve impedire l'assegnazione");
        invoke(selected, value, "set", new Class<?>[]{Object.class}, (Object) null);
        check(invoke(selected, value, "get") == null, "set(null) deve azzerare il valore");
        return 2;
    }

    private static BrokerFixture brokerFixture(Class<?> selected, boolean translator)
            throws Exception {
        Class<?> brokerType = Class.forName("org.apache.openjpa.kernel.Broker");
        Map<String, Integer> calls = new HashMap<>();
        Map<String, Object[]> lastArguments = new HashMap<>();
        Object delegate = Proxy.newProxyInstance(brokerType.getClassLoader(),
                new Class<?>[]{brokerType}, (proxy, method, arguments) -> {
                    String name = method.getName();
                    calls.merge(name, 1, Integer::sum);
                    lastArguments.put(name, arguments == null ? new Object[0] : arguments);
                    if (name.equals("hashCode")) return 37;
                    if (name.equals(EQUALS)) return proxy == arguments[0];
                    if (name.equals("toString")) return "broker-proxy";
                    if (name.equals("getMultithreaded")) return true;
                    if (name.equals(CLOSE)) throw new IllegalStateException("delegate");
                    return defaultValue(method.getReturnType());
                });
        Object wrapper;
        if (translator) {
            Class<?> translatorType = Class.forName(
                    "org.apache.openjpa.util.RuntimeExceptionTranslator");
            Object translatorProxy = Proxy.newProxyInstance(translatorType.getClassLoader(),
                    new Class<?>[]{translatorType}, (proxy, method, arguments) ->
                            new IllegalArgumentException("translated", (Throwable) arguments[0]));
            Constructor<?> constructor = selected.getConstructor(brokerType, translatorType);
            wrapper = constructor.newInstance(delegate, translatorProxy);
        } else {
            wrapper = selected.getConstructor(brokerType).newInstance(delegate);
        }
        return new BrokerFixture(delegate, wrapper, calls, lastArguments);
    }

    private static Object invoke(Class<?> owner, Object target, String name,
                                 Class<?>[] parameterTypes, Object... arguments) throws Exception {
        return owner.getMethod(name, parameterTypes).invoke(target, arguments);
    }

    private static Object invoke(Class<?> owner, Object target, String name) throws Exception {
        return invoke(owner, target, name, new Class<?>[0]);
    }

    private static RuntimeException expectRuntime(ThrowingAction action) throws Exception {
        try {
            action.run();
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof InvocationTargetException nested) {
                cause = nested.getCause();
            }
            if (cause instanceof RuntimeException runtime) {
                return runtime;
            }
            throw exception;
        }
        throw new AssertionError("Era attesa una RuntimeException");
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        return 0D;
    }

    private static String qualifiedName(String simpleName) {
        if (simpleName.equals(DELEGATING_BROKER)) {
            return "org.apache.openjpa.kernel.DelegatingBroker";
        }
        if (simpleName.equals(JPA_PROPERTIES)) {
            return "org.apache.openjpa.persistence.JPAProperties";
        }
        return "org.apache.openjpa.lib.conf.ObjectValue";
    }

    private static String status(boolean run) {
        return run ? "PASS" : NOT_RUN;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private interface ThrowingAction {
        void run() throws Exception;
    }

    record TestOutcome(String blackBox, String controlFlow, String mutationOriented,
                       int assertions, String failure) {
    }

    private record BrokerFixture(Object delegate, Object wrapper, Map<String, Integer> calls,
                                 Map<String, Object[]> lastArguments) {
    }

    private static final class SelectedClassLoader extends URLClassLoader {
        private final String selectedClass;

        private SelectedClassLoader(URL[] urls, ClassLoader parent, String selectedClass) {
            super(urls, parent);
            this.selectedClass = selectedClass;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            boolean childFirst = name.equals(selectedClass)
                    || name.startsWith("org.apache.openjpa.")
                    || name.startsWith("jakarta.");
            if (!childFirst) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    try {
                        loaded = findClass(name);
                    } catch (ClassNotFoundException exception) {
                        loaded = super.loadClass(name, resolve);
                    }
                }
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }
    }
}
