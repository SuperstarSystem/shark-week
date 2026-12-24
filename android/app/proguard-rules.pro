# For the release build once it shrinks; nothing uses this file yet.

# R8 names this class missing from io.opentelemetry.api.internal.ImmutableSpanContext, which comes
# with Anthropic's library. It is an annotation for a code generator and is not needed at run time.
-dontwarn com.google.auto.value.AutoValue
