import java.util.IdentityHashMap;

/** Arc's bucket iteration must not depend on JVM identity allocation.
 * Keep value hashes and equality intact. Assign per-class encounter numbers only
 * for keys that otherwise inherit Object.hashCode(). One process per battle. */
public final class KeyOrder {
    static final class Keys {
        final boolean identity;
        final IdentityHashMap<Object,Integer> numbers=new IdentityHashMap<>();
        Keys(Class<?> type) {
            try {identity=type.getMethod("hashCode").getDeclaringClass()==Object.class;}
            catch(NoSuchMethodException impossible){throw new AssertionError(impossible);}
        }
        synchronized int number(Object key){
            Integer n=numbers.get(key);
            if(n==null){n=numbers.size()+1;numbers.put(key,n);}
            return n;
        }
    }
    private static final ClassValue<Keys> byClass=new ClassValue<>(){
        protected Keys computeValue(Class<?> type){return new Keys(type);}
    };
    public static int bucketHash(Object key){
        Keys keys=byClass.get(key.getClass());
        return keys.identity?keys.number(key):key.hashCode();
    }
}
