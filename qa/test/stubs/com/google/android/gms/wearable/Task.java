package com.google.android.gms.wearable;
import java.util.function.Consumer;
public class Task<T>{final T value;final Exception error;Task(T t,Exception e){value=t;error=e;}public Task<T> addOnSuccessListener(Consumer<T> c){if(error==null)c.accept(value);return this;}public Task<T> addOnFailureListener(Consumer<Exception> c){if(error!=null)c.accept(error);return this;}}
