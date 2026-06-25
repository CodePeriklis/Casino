# Keep the Serializable DTOs intact so ObjectOutputStream/ObjectInputStream keeps working.
-keepnames class frout.** { *; }
-keepclassmembers class frout.** {
    static final long serialVersionUID;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
