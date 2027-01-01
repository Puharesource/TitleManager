//region block: polyfills
(function () {
  if (typeof Math.imul === 'undefined') {
    Math.imul = function imul(a, b) {
      return (a & 4.29490176E9) * (b & 65535) + (a & 65535) * (b | 0) | 0;
    };
  }
}());
(function () {
  if (typeof ArrayBuffer.isView === 'undefined') {
    ArrayBuffer.isView = function (a) {
      return a != null && a.__proto__ != null && a.__proto__.__proto__ === Int8Array.prototype.__proto__;
    };
  }
}());
(function () {
  if (typeof Array.prototype.fill === 'undefined') {
    // Polyfill from https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Global_Objects/Array/fill#Polyfill
    Object.defineProperty(Array.prototype, 'fill', {value: function (value) {
      // Steps 1-2.
      if (this == null) {
        throw new TypeError('this is null or not defined');
      }
      var O = Object(this); // Steps 3-5.
      var len = O.length >>> 0; // Steps 6-7.
      var start = arguments[1];
      var relativeStart = start >> 0; // Step 8.
      var k = relativeStart < 0 ? Math.max(len + relativeStart, 0) : Math.min(relativeStart, len); // Steps 9-10.
      var end = arguments[2];
      var relativeEnd = end === undefined ? len : end >> 0; // Step 11.
      var finalValue = relativeEnd < 0 ? Math.max(len + relativeEnd, 0) : Math.min(relativeEnd, len); // Step 12.
      while (k < finalValue) {
        O[k] = value;
        k++;
      }
      ; // Step 13.
      return O;
    }});
  }
  [Int8Array, Int16Array, Uint16Array, Int32Array, Float32Array, Float64Array].forEach(function (TypedArray) {
    if (typeof TypedArray.prototype.fill === 'undefined') {
      Object.defineProperty(TypedArray.prototype, 'fill', {value: Array.prototype.fill});
    }
  });
}());
(function () {
  if (typeof Math.clz32 === 'undefined') {
    Math.clz32 = function (log, LN2) {
      return function (x) {
        var asUint = x >>> 0;
        if (asUint === 0) {
          return 32;
        }
        return 31 - (log(asUint) / LN2 | 0) | 0; // the "| 0" acts like math.floor
      };
    }(Math.log, Math.LN2);
  }
}());
//endregion
//region block: imports
var imul_0 = Math.imul;
var isView = ArrayBuffer.isView;
var clz32 = Math.clz32;
//endregion
//region block: pre-declaration
initMetadataForInterface(CharSequence, 'CharSequence');
initMetadataForClass(Number_0, 'Number');
initMetadataForClass(Exception, 'Exception', Exception$Exception_init_$Create$, Error);
initMetadataForClass(RuntimeException, 'RuntimeException', RuntimeException$RuntimeException_init_$Create$, Exception);
initMetadataForClass(UnsupportedOperationException, 'UnsupportedOperationException', UnsupportedOperationException$UnsupportedOperationException_init_$Create$, RuntimeException);
initMetadataForClass(IllegalArgumentException, 'IllegalArgumentException', IllegalArgumentException$IllegalArgumentException_init_$Create$, RuntimeException);
initMetadataForClass(NoSuchElementException, 'NoSuchElementException', NoSuchElementException$NoSuchElementException_init_$Create$, RuntimeException);
initMetadataForClass(IndexOutOfBoundsException, 'IndexOutOfBoundsException', IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$, RuntimeException);
initMetadataForClass(IllegalStateException, 'IllegalStateException', IllegalStateException$IllegalStateException_init_$Create$, RuntimeException);
initMetadataForClass(ConcurrentModificationException, 'ConcurrentModificationException', ConcurrentModificationException$ConcurrentModificationException_init_$Create$, RuntimeException);
initMetadataForClass(ArithmeticException, 'ArithmeticException', ArithmeticException$ArithmeticException_init_$Create$, RuntimeException);
initMetadataForClass(Error_0, 'Error', Error$Error_init_$Create$, Error);
initMetadataForClass(NoClassDefFoundError, 'NoClassDefFoundError', VOID, Error_0);
initMetadataForClass(ExceptionInInitializerError, 'ExceptionInInitializerError', VOID, Error_0);
initMetadataForClass(NullPointerException, 'NullPointerException', NullPointerException$NullPointerException_init_$Create$, RuntimeException);
initMetadataForClass(ClassCastException, 'ClassCastException', ClassCastException$ClassCastException_init_$Create$, RuntimeException);
initMetadataForCompanion(Char$Companion);
initMetadataForClass(Char, 'Char');
initMetadataForInterface(Collection, 'Collection');
initMetadataForInterface(KtSet, 'Set', VOID, VOID, [Collection]);
initMetadataForInterface(KtList, 'List', VOID, VOID, [Collection]);
initMetadataForInterface(Map$Entry, 'Entry');
initMetadataForInterface(KtMap, 'Map');
initMetadataForCompanion(Long$Companion);
initMetadataForClass(Long, 'Long', VOID, Number_0);
initMetadataForInterface(FunctionAdapter, 'FunctionAdapter');
initMetadataForClass(ToStringTableEntry, 'ToStringTableEntry');
initMetadataForInterface(Comparator, 'Comparator');
initMetadataForObject(Unit, 'Unit');
initMetadataForClass(AbstractCollection, 'AbstractCollection', VOID, VOID, [Collection]);
initMetadataForClass(AbstractMutableCollection, 'AbstractMutableCollection', VOID, AbstractCollection, [Collection]);
initMetadataForClass(AbstractMutableList$IteratorImpl, 'IteratorImpl');
initMetadataForClass(AbstractMutableList$ListIteratorImpl, 'ListIteratorImpl', VOID, AbstractMutableList$IteratorImpl);
initMetadataForClass(AbstractMutableList, 'AbstractMutableList', VOID, AbstractMutableCollection, [KtList, Collection]);
initMetadataForClass(AbstractMutableList$SubList, 'SubList', VOID, AbstractMutableList);
initMetadataForClass(AbstractMap, 'AbstractMap', VOID, VOID, [KtMap]);
initMetadataForClass(AbstractMutableMap, 'AbstractMutableMap', VOID, AbstractMap, [KtMap]);
initMetadataForClass(AbstractMutableSet, 'AbstractMutableSet', VOID, AbstractMutableCollection, [KtSet, Collection]);
initMetadataForCompanion(ArrayList$Companion);
initMetadataForClass(ArrayList, 'ArrayList', ArrayList$ArrayList_init_$Create$, AbstractMutableList, [KtList, Collection]);
initMetadataForClass(HashMap, 'HashMap', HashMap$HashMap_init_$Create$, AbstractMutableMap, [KtMap]);
initMetadataForClass(HashMapKeys, 'HashMapKeys', VOID, AbstractMutableSet, [KtSet, Collection]);
initMetadataForClass(HashMapValues, 'HashMapValues', VOID, AbstractMutableCollection, [Collection]);
initMetadataForClass(HashMapEntrySetBase, 'HashMapEntrySetBase', VOID, AbstractMutableSet, [KtSet, Collection]);
initMetadataForClass(HashMapEntrySet, 'HashMapEntrySet', VOID, HashMapEntrySetBase);
initMetadataForClass(HashMapKeysDefault$iterator$1);
initMetadataForClass(HashMapKeysDefault, 'HashMapKeysDefault', VOID, AbstractMutableSet);
initMetadataForClass(HashMapValuesDefault$iterator$1);
initMetadataForClass(HashMapValuesDefault, 'HashMapValuesDefault', VOID, AbstractMutableCollection);
initMetadataForClass(HashSet, 'HashSet', HashSet$HashSet_init_$Create$, AbstractMutableSet, [KtSet, Collection]);
initMetadataForCompanion(InternalHashMap$Companion);
initMetadataForClass(InternalHashMap$Itr, 'Itr');
initMetadataForClass(InternalHashMap$KeysItr, 'KeysItr', VOID, InternalHashMap$Itr);
initMetadataForClass(InternalHashMap$ValuesItr, 'ValuesItr', VOID, InternalHashMap$Itr);
initMetadataForClass(InternalHashMap$EntriesItr, 'EntriesItr', VOID, InternalHashMap$Itr);
initMetadataForClass(InternalHashMap$EntryRef, 'EntryRef', VOID, VOID, [Map$Entry]);
function containsAllEntries(m) {
  var tmp$ret$0;
  $l$block_0: {
    // Inline function 'kotlin.collections.all' call
    var tmp;
    if (isInterface(m, Collection)) {
      tmp = m.k();
    } else {
      tmp = false;
    }
    if (tmp) {
      tmp$ret$0 = true;
      break $l$block_0;
    }
    var _iterator__ex2g4s = m.f();
    while (_iterator__ex2g4s.g()) {
      var element = _iterator__ex2g4s.h();
      // Inline function 'kotlin.js.unsafeCast' call
      // Inline function 'kotlin.js.asDynamic' call
      var entry = element;
      var tmp_0;
      if (!(entry == null) && isInterface(entry, Map$Entry)) {
        tmp_0 = this.q6(entry);
      } else {
        tmp_0 = false;
      }
      if (!tmp_0) {
        tmp$ret$0 = false;
        break $l$block_0;
      }
    }
    tmp$ret$0 = true;
  }
  return tmp$ret$0;
}
initMetadataForInterface(InternalMap, 'InternalMap');
initMetadataForClass(InternalHashMap, 'InternalHashMap', InternalHashMap$InternalHashMap_init_$Create$, VOID, [InternalMap]);
initMetadataForClass(LinkedHashMap, 'LinkedHashMap', LinkedHashMap$LinkedHashMap_init_$Create$, HashMap, [KtMap]);
initMetadataForClass(LinkedHashSet, 'LinkedHashSet', LinkedHashSet$LinkedHashSet_init_$Create$, HashSet, [KtSet, Collection]);
initMetadataForInterface(KProperty1, 'KProperty1');
initMetadataForClass(StringBuilder, 'StringBuilder', StringBuilder$StringBuilder_init_$Create$_0, VOID, [CharSequence]);
initMetadataForCompanion(Regex$Companion);
initMetadataForClass(Regex, 'Regex');
initMetadataForClass(sam$kotlin_Comparator$0, 'sam$kotlin_Comparator$0', VOID, VOID, [Comparator, FunctionAdapter]);
initMetadataForClass(AbstractList, 'AbstractList', VOID, AbstractCollection, [KtList]);
initMetadataForClass(AbstractList$SubList, 'SubList', VOID, AbstractList);
initMetadataForClass(AbstractList$IteratorImpl, 'IteratorImpl');
initMetadataForClass(AbstractList$ListIteratorImpl, 'ListIteratorImpl', VOID, AbstractList$IteratorImpl);
initMetadataForCompanion(AbstractList$Companion);
initMetadataForCompanion(AbstractMap$Companion);
initMetadataForCompanion(AbstractSet$Companion);
initMetadataForObject(EmptyList, 'EmptyList', VOID, VOID, [KtList]);
initMetadataForObject(EmptyIterator, 'EmptyIterator');
initMetadataForInterface(MapWithDefault, 'MapWithDefault', VOID, VOID, [KtMap]);
initMetadataForObject(EmptyMap, 'EmptyMap', VOID, VOID, [KtMap]);
initMetadataForClass(IntIterator, 'IntIterator');
initMetadataForClass(ReversedListReadOnly$listIterator$1);
initMetadataForClass(ReversedListReadOnly, 'ReversedListReadOnly', VOID, AbstractList);
initMetadataForObject(EmptySet, 'EmptySet', VOID, VOID, [KtSet]);
initMetadataForCompanion(IntRange$Companion);
initMetadataForClass(IntProgression, 'IntProgression');
initMetadataForClass(IntRange, 'IntRange', VOID, IntProgression);
initMetadataForClass(IntProgressionIterator, 'IntProgressionIterator', VOID, IntIterator);
initMetadataForCompanion(IntProgression$Companion);
initMetadataForClass(UnsafeLazyImpl, 'UnsafeLazyImpl');
initMetadataForObject(UNINITIALIZED_VALUE, 'UNINITIALIZED_VALUE');
initMetadataForClass(Pair, 'Pair');
initMetadataForCompanion(UInt$Companion);
initMetadataForClass(UInt, 'UInt');
initMetadataForClass(RichStyle, 'RichStyle', empty);
initMetadataForClass(Fields, 'Fields', Fields);
initMetadataForInterface(InlineElement, 'InlineElement');
initMetadataForClass(RichText, 'RichText', RichText);
initMetadataForInterface(GraphemeStyle, 'GraphemeStyle');
initMetadataForClass(InlineIcon, 'InlineIcon', VOID, VOID, [InlineElement]);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_text_GraphemeStyle$0, 'sam$dev_tarkan_titlemanager_engine_text_GraphemeStyle$0', VOID, VOID, [GraphemeStyle, FunctionAdapter]);
initMetadataForClass(Placeholder, 'Placeholder');
initMetadataForClass(Request, 'Request');
initMetadataForClass(Evaluation, 'Evaluation');
initMetadataForClass(Placeholders, 'Placeholders', Placeholders);
initMetadataForInterface(Provider, 'Provider');
initMetadataForInterface(Lookup, 'Lookup');
initMetadataForInterface(Transformation, 'Transformation');
initMetadataForClass(BrowserPlaceholders$sam$dev_tarkan_titlemanager_engine_placeholder_Provider$0, 'sam$dev_tarkan_titlemanager_engine_placeholder_Provider$0', VOID, VOID, [Provider, FunctionAdapter]);
initMetadataForClass(Placeholders_0, 'BrowserPlaceholders', Placeholders_0);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_placeholder_Transformation$0, 'sam$dev_tarkan_titlemanager_engine_placeholder_Transformation$0', VOID, VOID, [Transformation, FunctionAdapter]);
initMetadataForClass(AnimationFrame, 'AnimationFrame');
initMetadataForClass(AnimationDefinition, 'AnimationDefinition');
function startAt(startMillis) {
  return new AnimationInstance(this, startMillis);
}
initMetadataForInterface(PreparedAnimation, 'PreparedAnimation');
initMetadataForClass(AnimationInstance, 'AnimationInstance');
initMetadataForInterface(AnimationCompiler, 'AnimationCompiler');
initMetadataForClass(ExtensionPoint, 'ExtensionPoint', ExtensionPoint);
initMetadataForCompanion(AnimationEngine$Companion);
initMetadataForClass(AnimationEngine$Entry, 'Entry');
initMetadataForClass(AnimationEngine$Owner, 'Owner');
initMetadataForInterface(AnimationEffect, 'AnimationEffect');
initMetadataForClass(AnimationEngine$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0, 'sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0', VOID, VOID, [AnimationEffect, FunctionAdapter]);
initMetadataForClass(AnimationEngine, 'AnimationEngine', AnimationEngine$AnimationEngine_init_$Create$);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0, 'sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0', VOID, VOID, [AnimationCompiler, FunctionAdapter]);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_0, 'sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0', VOID, VOID, [AnimationCompiler, FunctionAdapter]);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_1, 'sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0', VOID, VOID, [AnimationCompiler, FunctionAdapter]);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_2, 'sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0', VOID, VOID, [AnimationCompiler, FunctionAdapter]);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0, 'sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0', VOID, VOID, [PreparedAnimation, FunctionAdapter]);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_0, 'sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0', VOID, VOID, [PreparedAnimation, FunctionAdapter]);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_1, 'sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0', VOID, VOID, [PreparedAnimation, FunctionAdapter]);
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_2, 'sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0', VOID, VOID, [PreparedAnimation, FunctionAdapter]);
initMetadataForObject(EffectFrames, 'EffectFrames');
initMetadataForClass(Animation, 'Animation');
initMetadataForClass(Playback, 'Playback');
initMetadataForClass(Frame, 'Frame');
initMetadataForClass(AnimationEngine_0, 'AnimationEngine', AnimationEngine_0);
initMetadataForClass(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0, 'sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0', VOID, VOID, [PreparedAnimation, FunctionAdapter]);
initMetadataForClass(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0, 'sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0', VOID, VOID, [AnimationCompiler, FunctionAdapter]);
initMetadataForClass(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0, 'sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0', VOID, VOID, [AnimationEffect, FunctionAdapter]);
initMetadataForClass(AnimationOwner, 'AnimationOwner');
initMetadataForInterface(Content, 'Content');
initMetadataForClass(Playback$Watch$sam$dev_tarkan_titlemanager_engine_placeholder_Lookup$0, 'sam$dev_tarkan_titlemanager_engine_placeholder_Lookup$0', VOID, VOID, [Lookup, FunctionAdapter]);
initMetadataForClass(Playback$Errors, 'Errors', Playback$Errors);
initMetadataForClass(Playback$Source, 'Source');
initMetadataForClass(Playback$Handle, 'Handle');
initMetadataForClass(Playback$Timeline, 'Timeline', Playback$Timeline);
initMetadataForClass(Playback$Watch, 'Watch');
initMetadataForClass(Playback_0, 'Playback');
initMetadataForInterface(Freshness, 'Freshness');
initMetadataForInterface(Observer, 'Observer');
initMetadataForClass(BrowserContent$sam$dev_tarkan_titlemanager_engine_playback_Content$0, 'sam$dev_tarkan_titlemanager_engine_playback_Content$0', VOID, VOID, [Content, FunctionAdapter]);
initMetadataForClass(Content_0, 'BrowserContent');
initMetadataForClass(Subscription, 'Subscription');
initMetadataForClass(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Freshness$0, 'sam$dev_tarkan_titlemanager_engine_playback_Freshness$0', VOID, VOID, [Freshness, FunctionAdapter]);
initMetadataForClass(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Observer$0, 'sam$dev_tarkan_titlemanager_engine_playback_Observer$0', VOID, VOID, [Observer, FunctionAdapter]);
initMetadataForClass(ReactivePlayback, 'ReactivePlayback');
initMetadataForClass(SidebarRow, 'SidebarRow');
initMetadataForClass(SidebarState, 'SidebarState');
initMetadataForClass(SidebarLine, 'SidebarLine');
initMetadataForClass(SidebarDefinition$Builder, 'Builder');
initMetadataForCompanion(SidebarDefinition$Companion);
initMetadataForClass(SidebarDefinition$sam$dev_tarkan_titlemanager_engine_playback_Observer$0, 'sam$dev_tarkan_titlemanager_engine_playback_Observer$0', VOID, VOID, [Observer, FunctionAdapter]);
initMetadataForClass(SidebarDefinition, 'SidebarDefinition');
initMetadataForClass(SidebarLayout, 'SidebarLayout');
initMetadataForClass(SidebarRowPlan, 'SidebarRowPlan');
initMetadataForClass(sam$dev_tarkan_titlemanager_engine_playback_Content$0, 'sam$dev_tarkan_titlemanager_engine_playback_Content$0', VOID, VOID, [Content, FunctionAdapter]);
initMetadataForInterface(SidebarListener, 'SidebarListener');
initMetadataForClass(SidebarInstance, 'SidebarInstance');
initMetadataForClass(BrowserSidebar$sam$dev_tarkan_titlemanager_minecraft_hud_sidebar_SidebarListener$0, 'sam$dev_tarkan_titlemanager_minecraft_hud_sidebar_SidebarListener$0', VOID, VOID, [SidebarListener, FunctionAdapter]);
initMetadataForClass(SidebarDefinition_0, 'BrowserSidebar');
initMetadataForClass(SidebarInstance_0, 'BrowserSidebarInstance');
//endregion
function CharSequence() {
}
function Number_0() {
}
function UnsupportedOperationException$UnsupportedOperationException_init_$Init$($this) {
  RuntimeException$RuntimeException_init_$Init$($this);
  UnsupportedOperationException.call($this);
  return $this;
}
function UnsupportedOperationException$UnsupportedOperationException_init_$Create$() {
  var tmp = UnsupportedOperationException$UnsupportedOperationException_init_$Init$(objectCreate(protoOf(UnsupportedOperationException)));
  captureStack(tmp, UnsupportedOperationException$UnsupportedOperationException_init_$Create$);
  return tmp;
}
function UnsupportedOperationException$UnsupportedOperationException_init_$Init$_0(message, $this) {
  RuntimeException$RuntimeException_init_$Init$_0(message, $this);
  UnsupportedOperationException.call($this);
  return $this;
}
function UnsupportedOperationException$UnsupportedOperationException_init_$Create$_0(message) {
  var tmp = UnsupportedOperationException$UnsupportedOperationException_init_$Init$_0(message, objectCreate(protoOf(UnsupportedOperationException)));
  captureStack(tmp, UnsupportedOperationException$UnsupportedOperationException_init_$Create$_0);
  return tmp;
}
function UnsupportedOperationException() {
  captureStack(this, UnsupportedOperationException);
}
function IllegalArgumentException$IllegalArgumentException_init_$Init$($this) {
  RuntimeException$RuntimeException_init_$Init$($this);
  IllegalArgumentException.call($this);
  return $this;
}
function IllegalArgumentException$IllegalArgumentException_init_$Create$() {
  var tmp = IllegalArgumentException$IllegalArgumentException_init_$Init$(objectCreate(protoOf(IllegalArgumentException)));
  captureStack(tmp, IllegalArgumentException$IllegalArgumentException_init_$Create$);
  return tmp;
}
function IllegalArgumentException$IllegalArgumentException_init_$Init$_0(message, $this) {
  RuntimeException$RuntimeException_init_$Init$_0(message, $this);
  IllegalArgumentException.call($this);
  return $this;
}
function IllegalArgumentException$IllegalArgumentException_init_$Create$_0(message) {
  var tmp = IllegalArgumentException$IllegalArgumentException_init_$Init$_0(message, objectCreate(protoOf(IllegalArgumentException)));
  captureStack(tmp, IllegalArgumentException$IllegalArgumentException_init_$Create$_0);
  return tmp;
}
function IllegalArgumentException() {
  captureStack(this, IllegalArgumentException);
}
function NoSuchElementException$NoSuchElementException_init_$Init$($this) {
  RuntimeException$RuntimeException_init_$Init$($this);
  NoSuchElementException.call($this);
  return $this;
}
function NoSuchElementException$NoSuchElementException_init_$Create$() {
  var tmp = NoSuchElementException$NoSuchElementException_init_$Init$(objectCreate(protoOf(NoSuchElementException)));
  captureStack(tmp, NoSuchElementException$NoSuchElementException_init_$Create$);
  return tmp;
}
function NoSuchElementException$NoSuchElementException_init_$Init$_0(message, $this) {
  RuntimeException$RuntimeException_init_$Init$_0(message, $this);
  NoSuchElementException.call($this);
  return $this;
}
function NoSuchElementException$NoSuchElementException_init_$Create$_0(message) {
  var tmp = NoSuchElementException$NoSuchElementException_init_$Init$_0(message, objectCreate(protoOf(NoSuchElementException)));
  captureStack(tmp, NoSuchElementException$NoSuchElementException_init_$Create$_0);
  return tmp;
}
function NoSuchElementException() {
  captureStack(this, NoSuchElementException);
}
function IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Init$($this) {
  RuntimeException$RuntimeException_init_$Init$($this);
  IndexOutOfBoundsException.call($this);
  return $this;
}
function IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$() {
  var tmp = IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Init$(objectCreate(protoOf(IndexOutOfBoundsException)));
  captureStack(tmp, IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$);
  return tmp;
}
function IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Init$_0(message, $this) {
  RuntimeException$RuntimeException_init_$Init$_0(message, $this);
  IndexOutOfBoundsException.call($this);
  return $this;
}
function IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0(message) {
  var tmp = IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Init$_0(message, objectCreate(protoOf(IndexOutOfBoundsException)));
  captureStack(tmp, IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0);
  return tmp;
}
function IndexOutOfBoundsException() {
  captureStack(this, IndexOutOfBoundsException);
}
function IllegalStateException$IllegalStateException_init_$Init$($this) {
  RuntimeException$RuntimeException_init_$Init$($this);
  IllegalStateException.call($this);
  return $this;
}
function IllegalStateException$IllegalStateException_init_$Create$() {
  var tmp = IllegalStateException$IllegalStateException_init_$Init$(objectCreate(protoOf(IllegalStateException)));
  captureStack(tmp, IllegalStateException$IllegalStateException_init_$Create$);
  return tmp;
}
function IllegalStateException$IllegalStateException_init_$Init$_0(message, $this) {
  RuntimeException$RuntimeException_init_$Init$_0(message, $this);
  IllegalStateException.call($this);
  return $this;
}
function IllegalStateException$IllegalStateException_init_$Create$_0(message) {
  var tmp = IllegalStateException$IllegalStateException_init_$Init$_0(message, objectCreate(protoOf(IllegalStateException)));
  captureStack(tmp, IllegalStateException$IllegalStateException_init_$Create$_0);
  return tmp;
}
function IllegalStateException() {
  captureStack(this, IllegalStateException);
}
function RuntimeException$RuntimeException_init_$Init$($this) {
  Exception$Exception_init_$Init$($this);
  RuntimeException.call($this);
  return $this;
}
function RuntimeException$RuntimeException_init_$Create$() {
  var tmp = RuntimeException$RuntimeException_init_$Init$(objectCreate(protoOf(RuntimeException)));
  captureStack(tmp, RuntimeException$RuntimeException_init_$Create$);
  return tmp;
}
function RuntimeException$RuntimeException_init_$Init$_0(message, $this) {
  Exception$Exception_init_$Init$_0(message, $this);
  RuntimeException.call($this);
  return $this;
}
function RuntimeException$RuntimeException_init_$Create$_0(message) {
  var tmp = RuntimeException$RuntimeException_init_$Init$_0(message, objectCreate(protoOf(RuntimeException)));
  captureStack(tmp, RuntimeException$RuntimeException_init_$Create$_0);
  return tmp;
}
function RuntimeException() {
  captureStack(this, RuntimeException);
}
function Exception$Exception_init_$Init$($this) {
  extendThrowable($this);
  Exception.call($this);
  return $this;
}
function Exception$Exception_init_$Create$() {
  var tmp = Exception$Exception_init_$Init$(objectCreate(protoOf(Exception)));
  captureStack(tmp, Exception$Exception_init_$Create$);
  return tmp;
}
function Exception$Exception_init_$Init$_0(message, $this) {
  extendThrowable($this, message);
  Exception.call($this);
  return $this;
}
function Exception() {
  captureStack(this, Exception);
}
function ConcurrentModificationException$ConcurrentModificationException_init_$Init$($this) {
  RuntimeException$RuntimeException_init_$Init$($this);
  ConcurrentModificationException.call($this);
  return $this;
}
function ConcurrentModificationException$ConcurrentModificationException_init_$Create$() {
  var tmp = ConcurrentModificationException$ConcurrentModificationException_init_$Init$(objectCreate(protoOf(ConcurrentModificationException)));
  captureStack(tmp, ConcurrentModificationException$ConcurrentModificationException_init_$Create$);
  return tmp;
}
function ConcurrentModificationException$ConcurrentModificationException_init_$Init$_0(message, $this) {
  RuntimeException$RuntimeException_init_$Init$_0(message, $this);
  ConcurrentModificationException.call($this);
  return $this;
}
function ConcurrentModificationException$ConcurrentModificationException_init_$Create$_0(message) {
  var tmp = ConcurrentModificationException$ConcurrentModificationException_init_$Init$_0(message, objectCreate(protoOf(ConcurrentModificationException)));
  captureStack(tmp, ConcurrentModificationException$ConcurrentModificationException_init_$Create$_0);
  return tmp;
}
function ConcurrentModificationException() {
  captureStack(this, ConcurrentModificationException);
}
function ArithmeticException$ArithmeticException_init_$Init$($this) {
  RuntimeException$RuntimeException_init_$Init$($this);
  ArithmeticException.call($this);
  return $this;
}
function ArithmeticException$ArithmeticException_init_$Create$() {
  var tmp = ArithmeticException$ArithmeticException_init_$Init$(objectCreate(protoOf(ArithmeticException)));
  captureStack(tmp, ArithmeticException$ArithmeticException_init_$Create$);
  return tmp;
}
function ArithmeticException$ArithmeticException_init_$Init$_0(message, $this) {
  RuntimeException$RuntimeException_init_$Init$_0(message, $this);
  ArithmeticException.call($this);
  return $this;
}
function ArithmeticException$ArithmeticException_init_$Create$_0(message) {
  var tmp = ArithmeticException$ArithmeticException_init_$Init$_0(message, objectCreate(protoOf(ArithmeticException)));
  captureStack(tmp, ArithmeticException$ArithmeticException_init_$Create$_0);
  return tmp;
}
function ArithmeticException() {
  captureStack(this, ArithmeticException);
}
function Error$Error_init_$Init$($this) {
  extendThrowable($this);
  Error_0.call($this);
  return $this;
}
function Error$Error_init_$Create$() {
  var tmp = Error$Error_init_$Init$(objectCreate(protoOf(Error_0)));
  captureStack(tmp, Error$Error_init_$Create$);
  return tmp;
}
function Error$Error_init_$Init$_0(message, $this) {
  extendThrowable($this, message);
  Error_0.call($this);
  return $this;
}
function Error$Error_init_$Init$_1(message, cause, $this) {
  extendThrowable($this, message, cause);
  Error_0.call($this);
  return $this;
}
function Error_0() {
  captureStack(this, Error_0);
}
function NoClassDefFoundError$NoClassDefFoundError_init_$Init$(message, $this) {
  Error$Error_init_$Init$_0(message, $this);
  NoClassDefFoundError.call($this);
  return $this;
}
function NoClassDefFoundError$NoClassDefFoundError_init_$Create$(message) {
  var tmp = NoClassDefFoundError$NoClassDefFoundError_init_$Init$(message, objectCreate(protoOf(NoClassDefFoundError)));
  captureStack(tmp, NoClassDefFoundError$NoClassDefFoundError_init_$Create$);
  return tmp;
}
function NoClassDefFoundError() {
  captureStack(this, NoClassDefFoundError);
}
function ExceptionInInitializerError$ExceptionInInitializerError_init_$Init$(cause, $this) {
  Error$Error_init_$Init$_1(null, cause, $this);
  ExceptionInInitializerError.call($this);
  return $this;
}
function ExceptionInInitializerError$ExceptionInInitializerError_init_$Create$(cause) {
  var tmp = ExceptionInInitializerError$ExceptionInInitializerError_init_$Init$(cause, objectCreate(protoOf(ExceptionInInitializerError)));
  captureStack(tmp, ExceptionInInitializerError$ExceptionInInitializerError_init_$Create$);
  return tmp;
}
function ExceptionInInitializerError() {
  captureStack(this, ExceptionInInitializerError);
}
function NullPointerException$NullPointerException_init_$Init$($this) {
  RuntimeException$RuntimeException_init_$Init$($this);
  NullPointerException.call($this);
  return $this;
}
function NullPointerException$NullPointerException_init_$Create$() {
  var tmp = NullPointerException$NullPointerException_init_$Init$(objectCreate(protoOf(NullPointerException)));
  captureStack(tmp, NullPointerException$NullPointerException_init_$Create$);
  return tmp;
}
function NullPointerException() {
  captureStack(this, NullPointerException);
}
function ClassCastException$ClassCastException_init_$Init$($this) {
  RuntimeException$RuntimeException_init_$Init$($this);
  ClassCastException.call($this);
  return $this;
}
function ClassCastException$ClassCastException_init_$Create$() {
  var tmp = ClassCastException$ClassCastException_init_$Init$(objectCreate(protoOf(ClassCastException)));
  captureStack(tmp, ClassCastException$ClassCastException_init_$Create$);
  return tmp;
}
function ClassCastException() {
  captureStack(this, ClassCastException);
}
function staticInitializationFailure(reason, className) {
  if (reason instanceof Error_0)
    throw reason;
  else {
    if (reason == null) {
      var tmp;
      if (className == null) {
        tmp = null;
      } else {
        // Inline function 'kotlin.let' call
        tmp = 'class ' + className;
      }
      var tmp2_elvis_lhs = tmp;
      var message = 'Could not initialize ' + (tmp2_elvis_lhs == null ? 'file' : tmp2_elvis_lhs);
      throw NoClassDefFoundError$NoClassDefFoundError_init_$Create$(message);
    } else {
      throw ExceptionInInitializerError$ExceptionInInitializerError_init_$Create$(reason);
    }
  }
}
function indexOf(_this__u8e3s4, element) {
  if (element == null) {
    var inductionVariable = 0;
    var last = _this__u8e3s4.length - 1 | 0;
    if (inductionVariable <= last)
      do {
        var index = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        if (_this__u8e3s4[index] == null) {
          return index;
        }
      }
       while (inductionVariable <= last);
  } else {
    var inductionVariable_0 = 0;
    var last_0 = _this__u8e3s4.length - 1 | 0;
    if (inductionVariable_0 <= last_0)
      do {
        var index_0 = inductionVariable_0;
        inductionVariable_0 = inductionVariable_0 + 1 | 0;
        if (equals(element, _this__u8e3s4[index_0])) {
          return index_0;
        }
      }
       while (inductionVariable_0 <= last_0);
  }
  return -1;
}
function joinToString(_this__u8e3s4, separator, prefix, postfix, limit, truncated, transform) {
  separator = separator === VOID ? ', ' : separator;
  prefix = prefix === VOID ? '' : prefix;
  postfix = postfix === VOID ? '' : postfix;
  limit = limit === VOID ? -1 : limit;
  truncated = truncated === VOID ? '...' : truncated;
  transform = transform === VOID ? null : transform;
  return joinTo(_this__u8e3s4, StringBuilder$StringBuilder_init_$Create$_0(), separator, prefix, postfix, limit, truncated, transform).toString();
}
function joinTo(_this__u8e3s4, buffer, separator, prefix, postfix, limit, truncated, transform) {
  separator = separator === VOID ? ', ' : separator;
  prefix = prefix === VOID ? '' : prefix;
  postfix = postfix === VOID ? '' : postfix;
  limit = limit === VOID ? -1 : limit;
  truncated = truncated === VOID ? '...' : truncated;
  transform = transform === VOID ? null : transform;
  buffer.d(prefix);
  var count = 0;
  var inductionVariable = 0;
  var last = _this__u8e3s4.length;
  $l$loop: while (inductionVariable < last) {
    var element = _this__u8e3s4[inductionVariable];
    inductionVariable = inductionVariable + 1 | 0;
    count = count + 1 | 0;
    if (count > 1) {
      buffer.d(separator);
    }
    if (limit < 0 || count <= limit) {
      appendElement(buffer, element, transform);
    } else
      break $l$loop;
  }
  if (limit >= 0 && count > limit) {
    buffer.d(truncated);
  }
  buffer.d(postfix);
  return buffer;
}
function toCollection(_this__u8e3s4, destination) {
  var inductionVariable = 0;
  var last = _this__u8e3s4.length;
  while (inductionVariable < last) {
    var item = _this__u8e3s4[inductionVariable];
    inductionVariable = inductionVariable + 1 | 0;
    destination.e(item);
  }
  return destination;
}
function joinToString_0(_this__u8e3s4, separator, prefix, postfix, limit, truncated, transform) {
  separator = separator === VOID ? ', ' : separator;
  prefix = prefix === VOID ? '' : prefix;
  postfix = postfix === VOID ? '' : postfix;
  limit = limit === VOID ? -1 : limit;
  truncated = truncated === VOID ? '...' : truncated;
  transform = transform === VOID ? null : transform;
  return joinTo_0(_this__u8e3s4, StringBuilder$StringBuilder_init_$Create$_0(), separator, prefix, postfix, limit, truncated, transform).toString();
}
function joinTo_0(_this__u8e3s4, buffer, separator, prefix, postfix, limit, truncated, transform) {
  separator = separator === VOID ? ', ' : separator;
  prefix = prefix === VOID ? '' : prefix;
  postfix = postfix === VOID ? '' : postfix;
  limit = limit === VOID ? -1 : limit;
  truncated = truncated === VOID ? '...' : truncated;
  transform = transform === VOID ? null : transform;
  buffer.d(prefix);
  var count = 0;
  var _iterator__ex2g4s = _this__u8e3s4.f();
  $l$loop: while (_iterator__ex2g4s.g()) {
    var element = _iterator__ex2g4s.h();
    count = count + 1 | 0;
    if (count > 1) {
      buffer.d(separator);
    }
    if (limit < 0 || count <= limit) {
      appendElement(buffer, element, transform);
    } else
      break $l$loop;
  }
  if (limit >= 0 && count > limit) {
    buffer.d(truncated);
  }
  buffer.d(postfix);
  return buffer;
}
function toList(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, Collection)) {
    switch (_this__u8e3s4.i()) {
      case 0:
        var tmp = emptyList();
        break;
      case 1:
        var tmp_0;
        if (isInterface(_this__u8e3s4, KtList)) {
          tmp_0 = _this__u8e3s4.j(0);
        } else {
          tmp_0 = _this__u8e3s4.f().h();
        }

        tmp = listOf(tmp_0);
        break;
      default:
        tmp = toMutableList(_this__u8e3s4);
        break;
    }
    return tmp;
  }
  return optimizeReadOnlyList(toMutableList_0(_this__u8e3s4));
}
function last(_this__u8e3s4) {
  if (_this__u8e3s4.k())
    throw NoSuchElementException$NoSuchElementException_init_$Create$_0('List is empty.');
  return _this__u8e3s4.j(get_lastIndex(_this__u8e3s4));
}
function plus(_this__u8e3s4, elements) {
  var result = ArrayList$ArrayList_init_$Create$_0(_this__u8e3s4.i() + elements.length | 0);
  result.o(_this__u8e3s4);
  addAll(result, elements);
  return result;
}
function distinct(_this__u8e3s4) {
  return toList(toMutableSet(_this__u8e3s4));
}
function toSet(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, Collection)) {
    switch (_this__u8e3s4.i()) {
      case 0:
        var tmp = emptySet();
        break;
      case 1:
        var tmp_0;
        if (isInterface(_this__u8e3s4, KtList)) {
          tmp_0 = _this__u8e3s4.j(0);
        } else {
          tmp_0 = _this__u8e3s4.f().h();
        }

        tmp = setOf(tmp_0);
        break;
      default:
        tmp = toCollection_0(_this__u8e3s4, LinkedHashSet$LinkedHashSet_init_$Create$_1(mapCapacity(_this__u8e3s4.i())));
        break;
    }
    return tmp;
  }
  return optimizeReadOnlySet(toCollection_0(_this__u8e3s4, LinkedHashSet$LinkedHashSet_init_$Create$()));
}
function first(_this__u8e3s4) {
  if (_this__u8e3s4.k())
    throw NoSuchElementException$NoSuchElementException_init_$Create$_0('List is empty.');
  return _this__u8e3s4.j(0);
}
function reversed(_this__u8e3s4) {
  var tmp;
  if (isInterface(_this__u8e3s4, Collection)) {
    tmp = _this__u8e3s4.i() <= 1;
  } else {
    tmp = false;
  }
  if (tmp)
    return toList(_this__u8e3s4);
  var list = toMutableList_0(_this__u8e3s4);
  reverse(list);
  return list;
}
function contains(_this__u8e3s4, element) {
  if (isInterface(_this__u8e3s4, Collection))
    return _this__u8e3s4.p(element);
  return indexOf_0(_this__u8e3s4, element) >= 0;
}
function toMutableList(_this__u8e3s4) {
  return ArrayList$ArrayList_init_$Create$_1(_this__u8e3s4);
}
function toMutableList_0(_this__u8e3s4) {
  if (isInterface(_this__u8e3s4, Collection))
    return toMutableList(_this__u8e3s4);
  return toCollection_0(_this__u8e3s4, ArrayList$ArrayList_init_$Create$());
}
function toMutableSet(_this__u8e3s4) {
  var tmp;
  if (isInterface(_this__u8e3s4, Collection)) {
    tmp = LinkedHashSet$LinkedHashSet_init_$Create$_0(_this__u8e3s4);
  } else {
    tmp = toCollection_0(_this__u8e3s4, LinkedHashSet$LinkedHashSet_init_$Create$());
  }
  return tmp;
}
function toCollection_0(_this__u8e3s4, destination) {
  var _iterator__ex2g4s = _this__u8e3s4.f();
  while (_iterator__ex2g4s.g()) {
    var item = _iterator__ex2g4s.h();
    destination.e(item);
  }
  return destination;
}
function indexOf_0(_this__u8e3s4, element) {
  if (isInterface(_this__u8e3s4, KtList))
    return _this__u8e3s4.q(element);
  var index = 0;
  var _iterator__ex2g4s = _this__u8e3s4.f();
  while (_iterator__ex2g4s.g()) {
    var item = _iterator__ex2g4s.h();
    checkIndexOverflow(index);
    if (equals(element, item))
      return index;
    index = index + 1 | 0;
  }
  return -1;
}
function until(_this__u8e3s4, to) {
  if (to <= -2147483648)
    return IntRange$Companion$getInstance().r_1;
  return numberRangeToNumber(_this__u8e3s4, to - 1 | 0);
}
function coerceAtMost(_this__u8e3s4, maximumValue) {
  return _this__u8e3s4 > maximumValue ? maximumValue : _this__u8e3s4;
}
function coerceAtLeast(_this__u8e3s4, minimumValue) {
  return _this__u8e3s4 < minimumValue ? minimumValue : _this__u8e3s4;
}
var Char$Companion$instance;
function Char$Companion$getInstance() {
  Char$static_init();
  return Char$Companion$instance;
}
var Char$static_init_state;
function Char$static_init() {
  var state = Char$static_init_state;
  if (!state)
    return Unit$instance;
  if (state === 2) {
    staticInitializationFailureWithClassName(Char);
  }
  Char$static_init_state = 0;
  try {
    if (Char$Companion$instance == null)
      new Char$Companion();
  } catch ($p) {
    var reason = $p;
    Char$static_init_state = 2;
    staticInitializationFailure(reason);
  }
}
function Char$__init__impl__fq95zl(value) {
  Char$static_init();
  return value;
}
function Char$_get_value__jhhj6a($this) {
  return $this;
}
function Char$compareTo_impl_dm7mnv($this, other) {
  return Char$_get_value__jhhj6a($this) - Char$_get_value__jhhj6a(other) | 0;
}
function Char$compareTo_impl_dm7mnv_0($this, other) {
  var tmp = ensureNotNull(other);
  return Char$compareTo_impl_dm7mnv($this.s_1, tmp instanceof Char ? tmp.s_1 : THROW_CCE());
}
function toString($this) {
  // Inline function 'kotlin.js.unsafeCast' call
  return String.fromCharCode(Char$_get_value__jhhj6a($this));
}
function Char$equals_impl_ep056o($this, other) {
  if (!(other instanceof Char))
    return false;
  return Char$_get_value__jhhj6a($this) === Char$_get_value__jhhj6a(other.s_1);
}
function Char$hashCode_impl_sv5zx8($this) {
  return Char$_get_value__jhhj6a($this);
}
function Char$Companion() {
  Char$Companion$instance = this;
  this.t_1 = Char$__init__impl__fq95zl(0);
  this.u_1 = Char$__init__impl__fq95zl(65535);
  this.v_1 = Char$__init__impl__fq95zl(55296);
  this.w_1 = Char$__init__impl__fq95zl(56319);
  this.x_1 = Char$__init__impl__fq95zl(56320);
  this.y_1 = Char$__init__impl__fq95zl(57343);
  this.z_1 = Char$__init__impl__fq95zl(55296);
  this.a1_1 = Char$__init__impl__fq95zl(57343);
  this.b1_1 = 2;
  this.c1_1 = 16;
}
function Char(value) {
  Char$Companion$getInstance();
  this.s_1 = value;
}
protoOf(Char).d1 = function (other) {
  return Char$compareTo_impl_dm7mnv(this.s_1, other);
};
protoOf(Char).e1 = function (other) {
  return Char$compareTo_impl_dm7mnv_0(this, other);
};
protoOf(Char).toString = function () {
  return toString(this.s_1);
};
protoOf(Char).equals = function (other) {
  return Char$equals_impl_ep056o(this.s_1, other);
};
protoOf(Char).hashCode = function () {
  return Char$hashCode_impl_sv5zx8(this.s_1);
};
function Collection() {
}
function KtSet() {
}
function KtList() {
}
function Map$Entry() {
}
function KtMap() {
}
function toString_0(_this__u8e3s4) {
  var tmp1_elvis_lhs = _this__u8e3s4 == null ? null : toString_1(_this__u8e3s4);
  return tmp1_elvis_lhs == null ? 'null' : tmp1_elvis_lhs;
}
var Long$Companion$instance;
function Long$Companion$getInstance() {
  Long$static_init();
  return Long$Companion$instance;
}
var Long$static_init_state;
function Long$static_init() {
  var state = Long$static_init_state;
  if (!state)
    return Unit$instance;
  if (state === 2) {
    staticInitializationFailureWithClassName(Long);
  }
  Long$static_init_state = 0;
  try {
    if (Long$Companion$instance == null)
      new Long$Companion();
  } catch ($p) {
    var reason = $p;
    Long$static_init_state = 2;
    staticInitializationFailure(reason);
  }
}
function Long$Companion() {
  Long$Companion$instance = this;
  this.o1_1 = new Long(0, -2147483648);
  this.p1_1 = new Long(-1, 2147483647);
  this.q1_1 = 8;
  this.r1_1 = 64;
}
function Long(low, high) {
  Long$Companion$getInstance();
  Long$static_init();
  Number_0.call(this);
  this.s1_1 = low;
  this.t1_1 = high;
}
protoOf(Long).u1 = function (other) {
  return compare(this, other);
};
protoOf(Long).e1 = function (other) {
  var tmp = ensureNotNull(other);
  return this.u1(tmp instanceof Long ? tmp : THROW_CCE());
};
protoOf(Long).toString = function () {
  return toStringImpl(this, 10);
};
protoOf(Long).equals = function (other) {
  var tmp;
  if (other instanceof Long) {
    tmp = equalsLong(this, other);
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(Long).hashCode = function () {
  return hashCode(this);
};
protoOf(Long).valueOf = function () {
  return toNumber(this);
};
function FunctionAdapter() {
}
function get_buf() {
  _init_properties_bitUtils_kt__nfcg4k();
  return buf;
}
var buf;
function get_bufFloat64() {
  _init_properties_bitUtils_kt__nfcg4k();
  return bufFloat64;
}
var bufFloat64;
var bufFloat32;
function get_bufInt32() {
  _init_properties_bitUtils_kt__nfcg4k();
  return bufInt32;
}
var bufInt32;
function get_lowIndex() {
  _init_properties_bitUtils_kt__nfcg4k();
  return lowIndex;
}
var lowIndex;
function get_highIndex() {
  _init_properties_bitUtils_kt__nfcg4k();
  return highIndex;
}
var highIndex;
function getNumberHashCode(obj) {
  _init_properties_bitUtils_kt__nfcg4k();
  var value = isNaN_0(obj) ? NaN : obj;
  // Inline function 'kotlin.js.jsBitwiseOr' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  if ((value | 0) === value) {
    return numberToInt(value);
  }
  get_bufFloat64()[0] = value;
  return imul_0(get_bufInt32()[get_highIndex()], 31) + get_bufInt32()[get_lowIndex()] | 0;
}
var properties_initialized_bitUtils_kt_i2bo3e;
function _init_properties_bitUtils_kt__nfcg4k() {
  var state = properties_initialized_bitUtils_kt_i2bo3e;
  if (!state)
    return Unit$instance;
  if (state === 2)
    staticInitializationFailureWithClassName();
  properties_initialized_bitUtils_kt_i2bo3e = 0;
  try {
    buf = new ArrayBuffer(8);
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    bufFloat64 = new Float64Array(get_buf());
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    bufFloat32 = new Float32Array(get_buf());
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    bufInt32 = new Int32Array(get_buf());
    // Inline function 'kotlin.run' call
    get_bufFloat64()[0] = -1.0;
    lowIndex = !(get_bufInt32()[0] === 0) ? 1 : 0;
    highIndex = 1 - get_lowIndex() | 0;
  } catch ($p) {
    var reason = $p;
    properties_initialized_bitUtils_kt_i2bo3e = 2;
    staticInitializationFailure(reason);
  }
}
var MAX_VALUE;
var MIN_VALUE;
var ToStringTable;
function compare(_this__u8e3s4, other) {
  if (_this__u8e3s4.t1_1 === other.t1_1) {
    return uintCompare(_this__u8e3s4.s1_1, other.s1_1);
  } else {
    return _this__u8e3s4.t1_1 < other.t1_1 ? -1 : 1;
  }
}
function convertToInt(_this__u8e3s4) {
  return _this__u8e3s4.s1_1;
}
function toNumber(_this__u8e3s4) {
  // Inline function 'kotlin.uintToDouble' call
  return _this__u8e3s4.t1_1 * 4.294967296E9 + (_this__u8e3s4.s1_1 >>> 0);
}
function toStringImpl(_this__u8e3s4, radix) {
  var low = _this__u8e3s4.s1_1;
  var high = _this__u8e3s4.t1_1;
  if (low >> 31 === high) {
    // Inline function 'kotlin.js.internal.boxedLong.jsToString' call
    return low.toString(radix);
  } else if (((high ^ high >> 10) & -2097152) === 0) {
    // Inline function 'kotlin.js.internal.boxedLong.jsToString' call
    return toNumber(_this__u8e3s4).toString(radix);
  } else {
    if (high >= 0) {
      return ulongToStringLarge(_this__u8e3s4, radix);
    } else {
      return '-' + ulongToStringLarge(negate(_this__u8e3s4), radix);
    }
  }
}
function equalsLong(_this__u8e3s4, other) {
  // Inline function 'kotlin.js.internal.boxedLong.bothZero' call
  return (_this__u8e3s4.t1_1 ^ other.t1_1 | _this__u8e3s4.s1_1 ^ other.s1_1) === 0;
}
function hashCode(l) {
  return l.s1_1 ^ l.t1_1;
}
function fromInt(value) {
  // Inline function 'kotlin.js.unsafeCast' call
  return new Long(value, value >> 31);
}
function ToStringTableEntry(w, d, mHat, paddingZeros) {
  this.w1_1 = w;
  this.x1_1 = d;
  this.y1_1 = mHat;
  this.z1_1 = paddingZeros;
}
function makeToStringTable() {
  // Inline function 'kotlin.arrayOfNulls' call
  var r = Array(37);
  var inductionVariable = 2;
  if (inductionVariable <= 36)
    do {
      var base = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      var barrier = 1073741824 / base | 0;
      var d = base;
      var w = 1;
      var paddingZeros = '0';
      while (d <= barrier) {
        d = imul_0(d, base);
        w = w + 1 | 0;
        paddingZeros = paddingZeros + '0';
      }
      var mHat = 1.0 / d + 2.6469779601696886E-23;
      r[base] = new ToStringTableEntry(w, d, mHat, paddingZeros);
    }
     while (inductionVariable <= 36);
  return r;
}
function ulongToStringLarge(value, base) {
  var entry = ensureNotNull(ToStringTable[base]);
  var d = entry.x1_1;
  var aHat = ulongToDouble(value);
  // Inline function 'kotlin.math.floor' call
  var x = aHat * entry.y1_1;
  var qHat = Math.floor(x);
  var tmp = convertToInt(value);
  // Inline function 'kotlin.js.internal.boxedLong.jsToInt32' call
  var tmp$ret$1 = qHat | 0;
  var rHat = tmp - imul_0(d, tmp$ret$1) | 0;
  if (rHat < 0) {
    qHat = qHat - 1.0;
    rHat = rHat + d | 0;
  }
  // Inline function 'kotlin.js.internal.boxedLong.jsToString' call
  var qStr = qHat.toString(base);
  // Inline function 'kotlin.js.internal.boxedLong.jsToString' call
  var rStr = rHat.toString(base);
  return qStr + substring(entry.z1_1, rStr.length) + rStr;
}
function negate(_this__u8e3s4) {
  var rlow = -_this__u8e3s4.s1_1 | 0;
  // Inline function 'kotlin.js.internal.boxedLong.boolToInt' call
  var rhigh = (-_this__u8e3s4.t1_1 | 0) - (!(rlow === 0) | 0) | 0;
  return new Long(rlow, rhigh);
}
function ulongToDouble(value) {
  var tmp0 = convertToInt(value);
  // Inline function 'kotlin.js.internal.boxedLong.toUnsignedNumber' call
  // Inline function 'kotlin.uintToDouble' call
  // Inline function 'kotlin.uintToDouble' call
  return (convertToInt(shiftRightUnsigned(value, 32)) >>> 0) * 4.294967296E9 + (tmp0 >>> 0);
}
function add(_this__u8e3s4, other) {
  var rlow = _this__u8e3s4.s1_1 + other.s1_1 | 0;
  // Inline function 'kotlin.uintToDouble' call
  // Inline function 'kotlin.uintToDouble' call
  // Inline function 'kotlin.js.internal.boxedLong.boolToInt' call
  var rhigh = (_this__u8e3s4.t1_1 + other.t1_1 | 0) + (rlow >>> 0 < _this__u8e3s4.s1_1 >>> 0 | 0) | 0;
  return new Long(rlow, rhigh);
}
function subtract(_this__u8e3s4, other) {
  var rlow = _this__u8e3s4.s1_1 - other.s1_1 | 0;
  // Inline function 'kotlin.uintToDouble' call
  // Inline function 'kotlin.uintToDouble' call
  // Inline function 'kotlin.js.internal.boxedLong.boolToInt' call
  var rhigh = (_this__u8e3s4.t1_1 - other.t1_1 | 0) - (rlow >>> 0 > _this__u8e3s4.s1_1 >>> 0 | 0) | 0;
  return new Long(rlow, rhigh);
}
function multiply(_this__u8e3s4, other) {
  var alow = _this__u8e3s4.s1_1;
  var blow = other.s1_1;
  var a0 = alow & 65535;
  var a1 = alow >>> 16 | 0;
  var b0 = blow & 65535;
  var b1 = blow >>> 16 | 0;
  var a0b0 = imul_0(a0, b0);
  var a1b0 = imul_0(a1, b0);
  var a0b1 = imul_0(a0, b1);
  var rlow = a0b0 + ((a1b0 + a0b1 | 0) << 16) | 0;
  var c1part = (a0b0 >>> 16 | 0) + a0b1 | 0;
  var rhigh = (((imul_0(alow, other.t1_1) + imul_0(_this__u8e3s4.t1_1, blow) | 0) + imul_0(a1, b1) | 0) + (c1part >>> 16 | 0) | 0) + (((c1part & 65535) + a1b0 | 0) >>> 16 | 0) | 0;
  return new Long(rlow, rhigh);
}
function divide(_this__u8e3s4, other) {
  var thisHigh = _this__u8e3s4.t1_1;
  var otherHigh = other.t1_1;
  var a = thisHigh < 0 ? negate(_this__u8e3s4) : _this__u8e3s4;
  var b = otherHigh < 0 ? negate(other) : other;
  var alo = a.s1_1;
  var ahi = a.t1_1;
  var blo = b.s1_1;
  var bhi = b.t1_1;
  var tmp;
  // Inline function 'kotlin.js.internal.boxedLong.bothZero' call
  if ((bhi | blo & -2097152) === 0) {
    // Inline function 'kotlin.toUInt' call
    var tmp0 = UInt$__init__impl__unqkj9(ahi);
    // Inline function 'kotlin.toUInt' call
    // Inline function 'kotlin.UInt.div' call
    var other_0 = UInt$__init__impl__unqkj9(blo);
    // Inline function 'kotlin.UInt.toInt' call
    var this_0 = uintDivide(tmp0, other_0);
    var quotHi = UInt$__get_data__impl__yvdep0(this_0);
    var k = ahi - imul_0(blo, quotHi) | 0;
    // Inline function 'kotlin.js.internal.boxedLong.toUnsignedNumber' call
    // Inline function 'kotlin.uintToDouble' call
    // Inline function 'kotlin.uintToDouble' call
    // Inline function 'kotlin.js.internal.boxedLong.jsToInt32' call
    var quotLo = ((k >>> 0) * 4.294967296E9 + (alo >>> 0)) / blo | 0;
    tmp = new Long(quotLo, quotHi);
  } else {
    // Inline function 'kotlin.js.internal.boxedLong.toUnsignedNumber' call
    // Inline function 'kotlin.uintToDouble' call
    // Inline function 'kotlin.uintToDouble' call
    var aHat = (ahi >>> 0) * 4.294967296E9 + (alo >>> 0);
    // Inline function 'kotlin.js.internal.boxedLong.toUnsignedNumber' call
    // Inline function 'kotlin.uintToDouble' call
    // Inline function 'kotlin.uintToDouble' call
    var bHat = (bhi >>> 0) * 4.294967296E9 + (blo >>> 0);
    // Inline function 'kotlin.js.internal.boxedLong.fromUnsignedSafeDouble' call
    var x = aHat / bHat + 0.00390625;
    // Inline function 'kotlin.js.internal.boxedLong.jsToInt32' call
    var tmp_0 = x | 0;
    // Inline function 'kotlin.js.internal.boxedLong.jsToInt32' call
    var tmp$ret$17 = x * 2.3283064365386963E-10 | 0;
    var qHat = new Long(tmp_0, tmp$ret$17);
    var rHat = subtract(a, multiply(b, qHat));
    tmp = isNegative(rHat) ? subtract(qHat, new Long(1, 0)) : qHat;
  }
  var q = tmp;
  if ((thisHigh ^ otherHigh) < 0) {
    return negate(q);
  } else {
    return q;
  }
}
function isNegative(_this__u8e3s4) {
  return _this__u8e3s4.t1_1 < 0;
}
function modulo(_this__u8e3s4, other) {
  var thisHigh = _this__u8e3s4.t1_1;
  var otherHigh = other.t1_1;
  var a = thisHigh < 0 ? negate(_this__u8e3s4) : _this__u8e3s4;
  var b = otherHigh < 0 ? negate(other) : other;
  var alo = a.s1_1;
  var ahi = a.t1_1;
  var blo = b.s1_1;
  var bhi = b.t1_1;
  var tmp;
  // Inline function 'kotlin.js.internal.boxedLong.bothZero' call
  if ((bhi | blo & -2097152) === 0) {
    // Inline function 'kotlin.toUInt' call
    var tmp0 = UInt$__init__impl__unqkj9(ahi);
    // Inline function 'kotlin.toUInt' call
    // Inline function 'kotlin.UInt.rem' call
    var other_0 = UInt$__init__impl__unqkj9(blo);
    // Inline function 'kotlin.UInt.toInt' call
    var this_0 = uintRemainder(tmp0, other_0);
    var k = UInt$__get_data__impl__yvdep0(this_0);
    // Inline function 'kotlin.js.internal.boxedLong.toUnsignedNumber' call
    // Inline function 'kotlin.uintToDouble' call
    // Inline function 'kotlin.uintToDouble' call
    // Inline function 'kotlin.js.internal.boxedLong.jsToInt32' call
    var quotLo = ((k >>> 0) * 4.294967296E9 + (alo >>> 0)) / blo | 0;
    var remLo = alo - imul_0(blo, quotLo) | 0;
    tmp = new Long(remLo, 0);
  } else {
    // Inline function 'kotlin.js.internal.boxedLong.toUnsignedNumber' call
    // Inline function 'kotlin.uintToDouble' call
    // Inline function 'kotlin.uintToDouble' call
    var aHat = (ahi >>> 0) * 4.294967296E9 + (alo >>> 0);
    // Inline function 'kotlin.js.internal.boxedLong.toUnsignedNumber' call
    // Inline function 'kotlin.uintToDouble' call
    // Inline function 'kotlin.uintToDouble' call
    var bHat = (bhi >>> 0) * 4.294967296E9 + (blo >>> 0);
    // Inline function 'kotlin.js.internal.boxedLong.fromUnsignedSafeDouble' call
    var x = aHat / bHat + 0.00390625;
    // Inline function 'kotlin.js.internal.boxedLong.jsToInt32' call
    var tmp_0 = x | 0;
    // Inline function 'kotlin.js.internal.boxedLong.jsToInt32' call
    var tmp$ret$17 = x * 2.3283064365386963E-10 | 0;
    var qHat = new Long(tmp_0, tmp$ret$17);
    var rHat = subtract(a, multiply(b, qHat));
    tmp = isNegative(rHat) ? add(rHat, b) : rHat;
  }
  var r = tmp;
  if (thisHigh < 0) {
    return negate(r);
  } else {
    return r;
  }
}
function shiftRightUnsigned(_this__u8e3s4, numBits) {
  if ((numBits & 32) === 0) {
    return new Long(_this__u8e3s4.s1_1 >>> numBits | 0 | _this__u8e3s4.t1_1 << 1 << (31 - numBits | 0), _this__u8e3s4.t1_1 >>> numBits | 0);
  } else {
    return new Long(_this__u8e3s4.t1_1 >>> numBits | 0, 0);
  }
}
function numberToLong(a) {
  var tmp;
  if (a instanceof Long) {
    tmp = a;
  } else {
    tmp = fromNumber(a);
  }
  return tmp;
}
function fromNumber(value) {
  if (value <= -9.223372036854776E18) {
    return MIN_VALUE;
  } else if (value >= 9.223372036854776E18) {
    return MAX_VALUE;
  } else {
    // Inline function 'kotlin.js.internal.boxedLong.jsToInt32' call
    var rawLow = value | 0;
    // Inline function 'kotlin.js.internal.boxedLong.jsToInt32' call
    var rawHigh = value * 2.3283064365386963E-10 | 0;
    return new Long(rawLow, value < 0 && !(rawLow === 0) ? rawHigh - 1 | 0 : rawHigh);
  }
}
function isString(a) {
  return typeof a === 'string';
}
function charCodeAt(_this__u8e3s4, index) {
  // Inline function 'kotlin.js.asDynamic' call
  return _this__u8e3s4.charCodeAt(index);
}
function charSequenceLength(a) {
  var tmp;
  if (isString(a)) {
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    tmp = a.length;
  } else {
    tmp = a.a();
  }
  return tmp;
}
function arrayToString(array) {
  return joinToString(array, ', ', '[', ']', VOID, VOID, arrayToString$lambda);
}
function contentEqualsInternal(_this__u8e3s4, other) {
  // Inline function 'kotlin.js.asDynamic' call
  var a = _this__u8e3s4;
  // Inline function 'kotlin.js.asDynamic' call
  var b = other;
  if (a === b)
    return true;
  if (a == null || b == null || !isArrayish(b) || a.length != b.length)
    return false;
  var inductionVariable = 0;
  var last = a.length;
  if (inductionVariable < last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      if (!equals(a[i], b[i])) {
        return false;
      }
    }
     while (inductionVariable < last);
  return true;
}
function contentHashCodeInternal(_this__u8e3s4) {
  // Inline function 'kotlin.js.asDynamic' call
  var a = _this__u8e3s4;
  if (a == null)
    return 0;
  var result = 1;
  var inductionVariable = 0;
  var last = a.length;
  if (inductionVariable < last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      result = imul_0(result, 31) + hashCode_0(a[i]) | 0;
    }
     while (inductionVariable < last);
  return result;
}
function arrayToString$lambda(it) {
  return toString_1(it);
}
function compareTo(a, b) {
  switch (typeof a) {
    case 'number':
      var tmp;
      if (typeof b === 'number') {
        tmp = doubleCompareTo(a, b);
      } else {
        if (b instanceof Long) {
          tmp = doubleCompareTo(a, toNumber(b));
        } else {
          tmp = primitiveCompareTo(a, b);
        }
      }

      var tmp_0 = tmp;
      break;
    case 'string':
    case 'boolean':
    case 'bigint':
      tmp_0 = primitiveCompareTo(a, b);
      break;
    default:
      tmp_0 = compareToDoNotIntrinsicify(a, b);
      break;
  }
  return tmp_0;
}
function doubleCompareTo(a, b) {
  var tmp;
  if (a < b) {
    tmp = -1;
  } else if (a > b) {
    tmp = 1;
  } else if (a === b) {
    var tmp_0;
    if (a !== 0) {
      tmp_0 = 0;
    } else {
      // Inline function 'kotlin.js.asDynamic' call
      var ia = 1 / a;
      var tmp_1;
      // Inline function 'kotlin.js.asDynamic' call
      if (ia === 1 / b) {
        tmp_1 = 0;
      } else {
        if (ia < 0) {
          tmp_1 = -1;
        } else {
          tmp_1 = 1;
        }
      }
      tmp_0 = tmp_1;
    }
    tmp = tmp_0;
  } else if (a !== a) {
    tmp = b !== b ? 0 : 1;
  } else {
    tmp = -1;
  }
  return tmp;
}
function primitiveCompareTo(a, b) {
  return a < b ? -1 : a > b ? 1 : 0;
}
function compareToDoNotIntrinsicify(a, b) {
  return a.e1(b);
}
function objectCreate(proto) {
  proto = proto === VOID ? null : proto;
  return Object.create(proto);
}
function defineProp(obj, name, getter, setter, enumerable) {
  return Object.defineProperty(obj, name, {configurable: true, get: getter, set: setter, enumerable: enumerable});
}
function getObjectHashCode(obj) {
  // Inline function 'kotlin.js.jsIn' call
  if (!('kotlinHashCodeValue$' in obj)) {
    var hash = calculateRandomHash();
    var descriptor = new Object();
    descriptor.value = hash;
    descriptor.enumerable = false;
    Object.defineProperty(obj, 'kotlinHashCodeValue$', descriptor);
  }
  // Inline function 'kotlin.js.unsafeCast' call
  return obj['kotlinHashCodeValue$'];
}
function calculateRandomHash() {
  // Inline function 'kotlin.js.jsBitwiseOr' call
  return Math.random() * 4.294967296E9 | 0;
}
function toString_1(o) {
  var tmp;
  if (o == null) {
    tmp = 'null';
  } else if (isArrayish(o)) {
    tmp = '[...]';
  } else if (!(typeof o.toString === 'function')) {
    tmp = anyToString(o);
  } else {
    // Inline function 'kotlin.js.unsafeCast' call
    tmp = o.toString();
  }
  return tmp;
}
function anyToString(o) {
  return Object.prototype.toString.call(o);
}
function equals(obj1, obj2) {
  if (obj1 == null) {
    return obj2 == null;
  }
  if (obj2 == null) {
    return false;
  }
  if (typeof obj1 === 'object' && typeof obj1.equals === 'function') {
    return obj1.equals(obj2);
  }
  if (obj1 !== obj1) {
    return obj2 !== obj2;
  }
  if (typeof obj1 === 'number' && typeof obj2 === 'number') {
    var tmp;
    if (obj1 === obj2) {
      var tmp_0;
      if (obj1 !== 0) {
        tmp_0 = true;
      } else {
        // Inline function 'kotlin.js.asDynamic' call
        // Inline function 'kotlin.js.asDynamic' call
        tmp_0 = 1 / obj1 === 1 / obj2;
      }
      tmp = tmp_0;
    } else {
      tmp = false;
    }
    return tmp;
  }
  if (isCallableReference(obj1) && isCallableReference(obj2)) {
    if (obj1 === obj2)
      return true;
    if (obj1.$id != obj2.$id)
      return false;
    if (obj1.$flags != obj2.$flags)
      return false;
    if (obj1.$arity != obj2.$arity)
      return false;
    if (obj1.$bound == null && obj2.$bound == null)
      return true;
    if (obj1.$bound === obj2.$bound)
      return true;
    if (!isJsArray(obj1.$bound) || !isJsArray(obj2.$bound))
      return false;
    // Inline function 'kotlin.js.unsafeCast' call
    var bound1 = obj1.$bound;
    // Inline function 'kotlin.js.unsafeCast' call
    var bound2 = obj2.$bound;
    return contentEqualsInternal(bound1, bound2);
  }
  return obj1 === obj2;
}
function hashCode_0(obj) {
  if (obj == null)
    return 0;
  var typeOf = typeof obj;
  switch (typeOf) {
    case 'object':
      var tmp = 'function' === typeof obj.hashCode ? obj.hashCode() : getObjectHashCode(obj);
      break;
    case 'function':
      tmp = isCallableReference(obj) ? getCallableReferenceHashCode(obj) : getObjectHashCode(obj);
      break;
    case 'number':
      tmp = getNumberHashCode(obj);
      break;
    case 'boolean':
      // Inline function 'kotlin.js.unsafeCast' call

      tmp = getBooleanHashCode(obj);
      break;
    case 'string':
      tmp = getStringHashCode(String(obj));
      break;
    case 'bigint':
      // Inline function 'kotlin.js.unsafeCast' call

      tmp = getBigIntHashCode(obj);
      break;
    case 'symbol':
      tmp = getSymbolHashCode(obj);
      break;
    default:
      tmp = function () {
        throw new Error('Unexpected typeof `' + typeOf + '`');
      }();
      break;
  }
  return tmp;
}
function getCallableReferenceHashCode(obj) {
  // Inline function 'kotlin.js.unsafeCast' call
  var hash = obj.$flags;
  hash = imul_0(31, hash) + hashCode_0(obj.$id) | 0;
  var tmp = imul_0(31, hash);
  var tmp0_elvis_lhs = obj.$arity;
  // Inline function 'kotlin.js.unsafeCast' call
  hash = tmp + (tmp0_elvis_lhs == null ? -1 : tmp0_elvis_lhs) | 0;
  var bound = obj.$bound;
  if (bound != null && isJsArray(bound)) {
    // Inline function 'kotlin.js.unsafeCast' call
    var boundArray = bound;
    hash = imul_0(31, hash) + contentHashCodeInternal(boundArray) | 0;
  }
  return hash;
}
function getBooleanHashCode(value) {
  return value ? 1231 : 1237;
}
function getStringHashCode(str) {
  var hash = 0;
  var length = str.length;
  var inductionVariable = 0;
  var last = length - 1 | 0;
  if (inductionVariable <= last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      // Inline function 'kotlin.js.asDynamic' call
      var code = str.charCodeAt(i);
      hash = imul_0(hash, 31) + code | 0;
    }
     while (!(i === last));
  return hash;
}
function getBigIntHashCode(value) {
  var shift32 = BigInt(32);
  var shift64 = BigInt(64);
  var mask = BigInt(4.294967295E9);
  var bigintZero = BigInt(0);
  var hashCode = 0;
  var bigNumber = value;
  var endValue = value < bigintZero ? BigInt(-1) : bigintZero;
  while (!(bigNumber === endValue)) {
    // Inline function 'kotlin.js.internal.and' call
    // Inline function 'kotlin.js.jsBitwiseAnd' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.internal.toNumber' call
    var this_0 = bigNumber & mask;
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    var low = Number(this_0);
    // Inline function 'kotlin.js.internal.shr' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.internal.and' call
    // Inline function 'kotlin.js.jsBitwiseAnd' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.internal.toNumber' call
    var this_1 = bigNumber >> shift32 & mask;
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    var high = Number(this_1);
    hashCode = hashCode ^ low ^ high;
    // Inline function 'kotlin.js.internal.shr' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    bigNumber = bigNumber >> shift64;
  }
  return hashCode;
}
function getSymbolHashCode(value) {
  var hashCodeMap = symbolIsSharable(value) ? getSymbolMap() : getSymbolWeakMap();
  var cachedHashCode = hashCodeMap.get(value);
  if (cachedHashCode !== VOID)
    return cachedHashCode;
  var hash = calculateRandomHash();
  hashCodeMap.set(value, hash);
  return hash;
}
function symbolIsSharable(symbol) {
  return Symbol.keyFor(symbol) != VOID;
}
function getSymbolMap() {
  if (symbolMap === VOID) {
    symbolMap = new Map();
  }
  return symbolMap;
}
function getSymbolWeakMap() {
  if (symbolWeakMap === VOID) {
    symbolWeakMap = new WeakMap();
  }
  return symbolWeakMap;
}
var symbolMap;
var symbolWeakMap;
function unboxIntrinsic(x) {
  // Inline function 'kotlin.error' call
  var message = 'Should be lowered';
  throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message));
}
function captureStack(instance, constructorFunction) {
  if (Error.captureStackTrace != null) {
    Error.captureStackTrace(instance, constructorFunction);
  } else {
    // Inline function 'kotlin.js.asDynamic' call
    instance.stack = (new Error()).stack;
  }
}
function protoOf(constructor) {
  return constructor.prototype;
}
function defineMessage(message, cause) {
  var tmp;
  if (isUndefined(message)) {
    var tmp_0;
    if (isUndefined(cause)) {
      tmp_0 = message;
    } else {
      var tmp1_elvis_lhs = cause == null ? null : cause.toString();
      tmp_0 = tmp1_elvis_lhs == null ? VOID : tmp1_elvis_lhs;
    }
    tmp = tmp_0;
  } else {
    tmp = message == null ? VOID : message;
  }
  return tmp;
}
function isUndefined(value) {
  return value === VOID;
}
function extendThrowable(this_, message, cause) {
  defineFieldOnInstance(this_, 'message', defineMessage(message, cause));
  defineFieldOnInstance(this_, 'cause', cause);
  defineFieldOnInstance(this_, 'name', Object.getPrototypeOf(this_).constructor.name);
}
function defineFieldOnInstance(this_, name, value) {
  Object.defineProperty(this_, name, {configurable: true, writable: true, value: value});
}
function THROW_NPE() {
  throw NullPointerException$NullPointerException_init_$Create$();
}
function THROW_CCE() {
  throw ClassCastException$ClassCastException_init_$Create$();
}
function ensureNotNull(v) {
  var tmp;
  if (v == null) {
    THROW_NPE();
  } else {
    tmp = v;
  }
  return tmp;
}
function jsGenerateInterfaceSymbol() {
  return generateInterfaceSymbolById();
}
function createMetadata(kind, name, defaultConstructor, associatedObjectKey, associatedObjects, suspendArity) {
  var undef = VOID;
  return {kind: kind, simpleName: name, associatedObjectKey: associatedObjectKey, associatedObjects: associatedObjects, suspendArity: suspendArity, $kClass$: undef, defaultConstructor: defaultConstructor};
}
function initMetadataForClass(ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects) {
  var kind = 'class';
  initMetadataFor(kind, ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects);
}
function initMetadataFor(kind, ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects) {
  if (!(parent == null)) {
    ctor.prototype = Object.create(parent.prototype);
    ctor.prototype.constructor = ctor;
  }
  var metadata = createMetadata(kind, name, defaultConstructor, associatedObjectKey, associatedObjects, suspendArity);
  ctor.$metadata$ = metadata;
  var prototype = ctor.prototype;
  if (!(interfaces == null)) {
    var inductionVariable = 0;
    var last = interfaces.length;
    while (inductionVariable < last) {
      var i = interfaces[inductionVariable];
      inductionVariable = inductionVariable + 1 | 0;
      Object.assign(prototype, i.prototype);
      prototype[i.Symbol] = true;
    }
  }
  if (kind === 'interface') {
    ctor.Symbol = generateInterfaceSymbolById();
  }
}
function generateInterfaceSymbolById() {
  return '#__interface_' + generateInterfaceId();
}
function generateInterfaceId() {
  if (globalInterfaceId === VOID) {
    globalInterfaceId = 0;
  }
  // Inline function 'kotlin.js.unsafeCast' call
  globalInterfaceId = globalInterfaceId + 1 | 0;
  return globalInterfaceId;
}
var globalInterfaceId;
function initMetadataForObject(ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects) {
  var kind = 'object';
  initMetadataFor(kind, ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects);
}
function initMetadataForInterface(ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects) {
  var kind = 'interface';
  initMetadataFor(kind, ctor, name, defaultConstructor, parent, interfaces, suspendArity, associatedObjectKey, associatedObjects);
}
function initMetadataForLambda(ctor, parent, interfaces, suspendArity) {
  initMetadataForClass(ctor, 'Lambda', VOID, parent, interfaces, suspendArity);
}
function initMetadataForCoroutine(ctor, parent, interfaces, suspendArity) {
  initMetadataForClass(ctor, 'Coroutine', VOID, parent, interfaces, suspendArity);
}
function initMetadataForFunctionReference(ctor, parent, interfaces, suspendArity) {
  initMetadataForClass(ctor, 'FunctionReference', VOID, parent, interfaces, suspendArity);
}
function initMetadataForCompanion(ctor, parent, interfaces, suspendArity) {
  initMetadataForObject(ctor, 'Companion', VOID, parent, interfaces, suspendArity);
}
function numberToInt(a) {
  var tmp;
  if (a instanceof Long) {
    tmp = convertToInt(a);
  } else {
    tmp = doubleToInt(a);
  }
  return tmp;
}
function doubleToInt(a) {
  var tmp;
  if (a > 2147483647) {
    tmp = 2147483647;
  } else if (a < -2147483648) {
    tmp = -2147483648;
  } else {
    // Inline function 'kotlin.js.jsBitwiseOr' call
    tmp = a | 0;
  }
  return tmp;
}
function numberRangeToNumber(start, endInclusive) {
  return new IntRange(start, endInclusive);
}
function get_propertyRefClassMetadataCache() {
  _init_properties_reflectRuntime_kt__5r4uu3();
  return propertyRefClassMetadataCache;
}
var propertyRefClassMetadataCache;
function metadataObject() {
  _init_properties_reflectRuntime_kt__5r4uu3();
  return createMetadata('class');
}
function getPropertyCallableRef(name, paramCount, superType, getter, setter, linkageError) {
  _init_properties_reflectRuntime_kt__5r4uu3();
  getter.get = getter;
  getter.set = setter;
  getter.callableName = name;
  // Inline function 'kotlin.js.unsafeCast' call
  return getPropertyRefClass(getter, getKPropMetadata(paramCount, setter), superType);
}
function getPropertyRefClass(obj, metadata, superType) {
  _init_properties_reflectRuntime_kt__5r4uu3();
  obj.$metadata$ = metadata;
  obj.constructor = obj;
  var symbol = superType.Symbol;
  if (symbol != null) {
    // Inline function 'kotlin.js.asDynamic' call
    obj[symbol] = true;
  }
  Object.assign(obj, superType.prototype);
  return obj;
}
function getKPropMetadata(paramCount, setter) {
  _init_properties_reflectRuntime_kt__5r4uu3();
  return get_propertyRefClassMetadataCache()[paramCount][setter == null ? 0 : 1];
}
function constructCallableReference(callable, arity, flags, signatureId, name, bounds) {
  _init_properties_reflectRuntime_kt__5r4uu3();
  callable.callableName = name;
  callable.$flags = flags;
  callable.$arity = arity;
  callable.$id = signatureId;
  callable.$bound = bounds;
  return callable;
}
var properties_initialized_reflectRuntime_kt_inkhwd;
function _init_properties_reflectRuntime_kt__5r4uu3() {
  var state = properties_initialized_reflectRuntime_kt_inkhwd;
  if (!state)
    return Unit$instance;
  if (state === 2)
    staticInitializationFailureWithClassName();
  properties_initialized_reflectRuntime_kt_inkhwd = 0;
  try {
    // Inline function 'kotlin.arrayOf' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.arrayOf' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.arrayOf' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.arrayOf' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    propertyRefClassMetadataCache = [[metadataObject(), metadataObject()], [metadataObject(), metadataObject()], [metadataObject(), metadataObject()]];
  } catch ($p) {
    var reason = $p;
    properties_initialized_reflectRuntime_kt_inkhwd = 2;
    staticInitializationFailure(reason);
  }
}
function staticInitializationFailureWithClassName(ctor) {
  var tmp1_safe_receiver = ctor == null ? null : ctor.$metadata$;
  staticInitializationFailure(null, tmp1_safe_receiver == null ? null : tmp1_safe_receiver.simpleName);
}
function isArrayish(o) {
  return isJsArray(o) || isView(o);
}
function isJsArray(obj) {
  // Inline function 'kotlin.js.unsafeCast' call
  return Array.isArray(obj);
}
function isCallableReference(value) {
  return typeof value === 'function' && value.$flags != null && value.$arity != null;
}
function isInterface(obj, iface) {
  return obj[iface.Symbol] === true;
}
function isCharSequence(value) {
  return typeof value === 'string' || isInterface(value, CharSequence);
}
var VOID;
function copyOf(_this__u8e3s4, newSize) {
  // Inline function 'kotlin.require' call
  if (!(newSize >= 0)) {
    var message = 'Invalid new array size: ' + newSize + '.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  var size = _this__u8e3s4.length;
  var tmp;
  if (newSize < 16 || size < 16) {
    tmp = fillFrom(_this__u8e3s4, new Int32Array(newSize));
  } else if (newSize > size) {
    // Inline function 'kotlin.also' call
    var this_0 = new Int32Array(newSize);
    // Inline function 'kotlin.js.asDynamic' call
    this_0.set(_this__u8e3s4);
    tmp = this_0;
  } else {
    // Inline function 'kotlin.js.asDynamic' call
    tmp = _this__u8e3s4.slice(0, newSize);
  }
  return tmp;
}
function copyOf_0(_this__u8e3s4, newSize) {
  // Inline function 'kotlin.require' call
  if (!(newSize >= 0)) {
    var message = 'Invalid new array size: ' + newSize + '.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  return arrayCopyResize(_this__u8e3s4, newSize, null);
}
function asList(_this__u8e3s4) {
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  return new ArrayList(_this__u8e3s4);
}
function reverse(_this__u8e3s4) {
  var midPoint = (_this__u8e3s4.i() / 2 | 0) - 1 | 0;
  if (midPoint < 0)
    return Unit$instance;
  var reverseIndex = get_lastIndex(_this__u8e3s4);
  var inductionVariable = 0;
  if (inductionVariable <= midPoint)
    do {
      var index = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      var tmp = _this__u8e3s4.j(index);
      _this__u8e3s4.a2(index, _this__u8e3s4.j(reverseIndex));
      _this__u8e3s4.a2(reverseIndex, tmp);
      reverseIndex = reverseIndex - 1 | 0;
    }
     while (!(index === midPoint));
}
function Comparator() {
}
function takeHighestOneBit(_this__u8e3s4) {
  var tmp;
  if (_this__u8e3s4 === 0) {
    tmp = 0;
  } else {
    // Inline function 'kotlin.countLeadingZeroBits' call
    tmp = 1 << (31 - clz32(_this__u8e3s4) | 0);
  }
  return tmp;
}
function isNaN_0(_this__u8e3s4) {
  return Number.isNaN(_this__u8e3s4);
}
var Unit$instance;
function Unit$getInstance() {
  return Unit$instance;
}
function Unit() {
}
protoOf(Unit).toString = function () {
  return 'kotlin.Unit';
};
function uintCompare(v1, v2) {
  var tmp;
  if (v1 === v2) {
    tmp = 0;
  } else {
    // Inline function 'kotlin.uintToDouble' call
    // Inline function 'kotlin.uintToDouble' call
    if (v1 >>> 0 < v2 >>> 0) {
      tmp = -1;
    } else {
      tmp = 1;
    }
  }
  return tmp;
}
function uintDivide(v1, v2) {
  // Inline function 'kotlin.UInt.toInt' call
  // Inline function 'kotlin.uintToDouble' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  var d1 = UInt$__get_data__impl__yvdep0(v1) >>> 0;
  // Inline function 'kotlin.UInt.toInt' call
  // Inline function 'kotlin.uintToDouble' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  var d2 = UInt$__get_data__impl__yvdep0(v2) >>> 0;
  // Inline function 'kotlin.toUInt' call
  var this_0 = d1 / d2 | 0;
  return UInt$__init__impl__unqkj9(this_0);
}
function uintRemainder(v1, v2) {
  // Inline function 'kotlin.UInt.toInt' call
  // Inline function 'kotlin.uintToDouble' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  var d1 = UInt$__get_data__impl__yvdep0(v1) >>> 0;
  // Inline function 'kotlin.UInt.toInt' call
  // Inline function 'kotlin.uintToDouble' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  var d2 = UInt$__get_data__impl__yvdep0(v2) >>> 0;
  // Inline function 'kotlin.toUInt' call
  var this_0 = d1 % d2 | 0;
  return UInt$__init__impl__unqkj9(this_0);
}
function copyToArray(collection) {
  var tmp;
  // Inline function 'kotlin.js.asDynamic' call
  if (collection.toArray !== undefined) {
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    tmp = collection.toArray();
  } else {
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp = collectionToArray(collection);
  }
  return tmp;
}
function checkIndexOverflow(index) {
  if (index < 0) {
    throwIndexOverflow();
  }
  return index;
}
function collectionToArray(collection) {
  return collectionToArrayCommonImpl(collection);
}
function listOf(element) {
  // Inline function 'kotlin.arrayOf' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  var tmp$ret$0 = [element];
  return new ArrayList(tmp$ret$0);
}
function mapCapacity(expectedSize) {
  return expectedSize;
}
function setOf(element) {
  return hashSetOf([element]);
}
function AbstractMutableCollection() {
  AbstractCollection.call(this);
}
protoOf(AbstractMutableCollection).b2 = function (element) {
  this.c2();
  var iterator = this.f();
  while (iterator.g()) {
    if (equals(iterator.h(), element)) {
      iterator.d2();
      return true;
    }
  }
  return false;
};
protoOf(AbstractMutableCollection).o = function (elements) {
  this.c2();
  var modified = false;
  var _iterator__ex2g4s = elements.f();
  while (_iterator__ex2g4s.g()) {
    var element = _iterator__ex2g4s.h();
    if (this.e(element))
      modified = true;
  }
  return modified;
};
protoOf(AbstractMutableCollection).e2 = function () {
  this.c2();
  var iterator = this.f();
  while (iterator.g()) {
    iterator.h();
    iterator.d2();
  }
};
protoOf(AbstractMutableCollection).toJSON = function () {
  return this.toArray();
};
protoOf(AbstractMutableCollection).c2 = function () {
};
function AbstractMutableList$IteratorImpl($outer) {
  this.h2_1 = $outer;
  this.f2_1 = 0;
  this.g2_1 = -1;
}
protoOf(AbstractMutableList$IteratorImpl).g = function () {
  return this.f2_1 < this.h2_1.i();
};
protoOf(AbstractMutableList$IteratorImpl).h = function () {
  if (!this.g())
    throw NoSuchElementException$NoSuchElementException_init_$Create$();
  var _unary__edvuaz = this.f2_1;
  this.f2_1 = _unary__edvuaz + 1 | 0;
  this.g2_1 = _unary__edvuaz;
  return this.h2_1.j(this.g2_1);
};
protoOf(AbstractMutableList$IteratorImpl).d2 = function () {
  // Inline function 'kotlin.check' call
  if (!!(this.g2_1 === -1)) {
    var message = 'Call next() or previous() before removing element from the iterator.';
    throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message));
  }
  this.h2_1.j2(this.g2_1);
  this.f2_1 = this.g2_1;
  this.g2_1 = -1;
};
function AbstractMutableList$ListIteratorImpl($outer, index) {
  this.n2_1 = $outer;
  AbstractMutableList$IteratorImpl.call(this, $outer);
  AbstractList$Companion$instance.p2(index, this.n2_1.i());
  this.f2_1 = index;
}
protoOf(AbstractMutableList$ListIteratorImpl).q2 = function () {
  return this.f2_1 > 0;
};
protoOf(AbstractMutableList$ListIteratorImpl).r2 = function () {
  if (!this.q2())
    throw NoSuchElementException$NoSuchElementException_init_$Create$();
  this.f2_1 = this.f2_1 - 1 | 0;
  this.g2_1 = this.f2_1;
  return this.n2_1.j(this.g2_1);
};
function AbstractMutableList$SubList(list, fromIndex, toIndex) {
  AbstractMutableList.call(this);
  this.t2_1 = list;
  this.u2_1 = fromIndex;
  this.v2_1 = 0;
  AbstractList$Companion$instance.w2(this.u2_1, toIndex, this.t2_1.i());
  this.v2_1 = toIndex - this.u2_1 | 0;
}
protoOf(AbstractMutableList$SubList).x2 = function (index, element) {
  AbstractList$Companion$instance.p2(index, this.v2_1);
  this.t2_1.x2(this.u2_1 + index | 0, element);
  this.v2_1 = this.v2_1 + 1 | 0;
};
protoOf(AbstractMutableList$SubList).j = function (index) {
  AbstractList$Companion$instance.y2(index, this.v2_1);
  return this.t2_1.j(this.u2_1 + index | 0);
};
protoOf(AbstractMutableList$SubList).j2 = function (index) {
  AbstractList$Companion$instance.y2(index, this.v2_1);
  var result = this.t2_1.j2(this.u2_1 + index | 0);
  this.v2_1 = this.v2_1 - 1 | 0;
  return result;
};
protoOf(AbstractMutableList$SubList).a2 = function (index, element) {
  AbstractList$Companion$instance.y2(index, this.v2_1);
  return this.t2_1.a2(this.u2_1 + index | 0, element);
};
protoOf(AbstractMutableList$SubList).z2 = function (fromIndex, toIndex) {
  this.t2_1.z2(this.u2_1 + fromIndex | 0, this.u2_1 + toIndex | 0);
  this.v2_1 = this.v2_1 - (toIndex - fromIndex | 0) | 0;
};
protoOf(AbstractMutableList$SubList).i = function () {
  return this.v2_1;
};
protoOf(AbstractMutableList$SubList).c2 = function () {
  return this.t2_1.c2();
};
function AbstractMutableList() {
  AbstractMutableCollection.call(this);
  this.i2_1 = 0;
}
protoOf(AbstractMutableList).e = function (element) {
  this.c2();
  this.x2(this.i(), element);
  return true;
};
protoOf(AbstractMutableList).e2 = function () {
  this.c2();
  this.z2(0, this.i());
};
protoOf(AbstractMutableList).f = function () {
  return new AbstractMutableList$IteratorImpl(this);
};
protoOf(AbstractMutableList).p = function (element) {
  return this.q(element) >= 0;
};
protoOf(AbstractMutableList).q = function (element) {
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.collections.indexOfFirst' call
    var index = 0;
    var _iterator__ex2g4s = this.f();
    while (_iterator__ex2g4s.g()) {
      var item = _iterator__ex2g4s.h();
      if (equals(item, element)) {
        tmp$ret$0 = index;
        break $l$block;
      }
      index = index + 1 | 0;
    }
    tmp$ret$0 = -1;
  }
  return tmp$ret$0;
};
protoOf(AbstractMutableList).g1 = function (index) {
  return new AbstractMutableList$ListIteratorImpl(this, index);
};
protoOf(AbstractMutableList).h1 = function (fromIndex, toIndex) {
  return new AbstractMutableList$SubList(this, fromIndex, toIndex);
};
protoOf(AbstractMutableList).z2 = function (fromIndex, toIndex) {
  var iterator = this.g1(fromIndex);
  // Inline function 'kotlin.repeat' call
  var times = toIndex - fromIndex | 0;
  var inductionVariable = 0;
  if (inductionVariable < times)
    do {
      var index = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      iterator.h();
      iterator.d2();
    }
     while (inductionVariable < times);
};
protoOf(AbstractMutableList).equals = function (other) {
  if (other === this)
    return true;
  if (!(!(other == null) && isInterface(other, KtList)))
    return false;
  return AbstractList$Companion$instance.a3(this, other);
};
protoOf(AbstractMutableList).hashCode = function () {
  return AbstractList$Companion$instance.b3(this);
};
function AbstractMutableMap() {
  AbstractMap.call(this);
  this.e3_1 = null;
  this.f3_1 = null;
}
protoOf(AbstractMutableMap).g3 = function () {
  return new HashMapKeysDefault(this);
};
protoOf(AbstractMutableMap).h3 = function () {
  return new HashMapValuesDefault(this);
};
protoOf(AbstractMutableMap).i3 = function () {
  var tmp0_elvis_lhs = this.e3_1;
  var tmp;
  if (tmp0_elvis_lhs == null) {
    // Inline function 'kotlin.also' call
    var this_0 = this.g3();
    this.e3_1 = this_0;
    tmp = this_0;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  return tmp;
};
protoOf(AbstractMutableMap).j3 = function () {
  var tmp0_elvis_lhs = this.f3_1;
  var tmp;
  if (tmp0_elvis_lhs == null) {
    // Inline function 'kotlin.also' call
    var this_0 = this.h3();
    this.f3_1 = this_0;
    tmp = this_0;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  return tmp;
};
protoOf(AbstractMutableMap).e2 = function () {
  this.n1().e2();
};
protoOf(AbstractMutableMap).l3 = function (key) {
  this.c2();
  var iter = this.n1().f();
  while (iter.g()) {
    var entry = iter.h();
    var k = entry.i1();
    if (equals(key, k)) {
      var value = entry.j1();
      iter.d2();
      return value;
    }
  }
  return null;
};
protoOf(AbstractMutableMap).c2 = function () {
};
function AbstractMutableSet() {
  AbstractMutableCollection.call(this);
}
protoOf(AbstractMutableSet).equals = function (other) {
  if (other === this)
    return true;
  if (!(!(other == null) && isInterface(other, KtSet)))
    return false;
  return AbstractSet$Companion$instance.p3(this, other);
};
protoOf(AbstractMutableSet).hashCode = function () {
  return AbstractSet$Companion$instance.q3(this);
};
function arrayOfUninitializedElements(capacity) {
  // Inline function 'kotlin.require' call
  if (!(capacity >= 0)) {
    var message = 'capacity must be non-negative.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  // Inline function 'kotlin.arrayOfNulls' call
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  return Array(capacity);
}
function resetRange(_this__u8e3s4, fromIndex, toIndex) {
  // Inline function 'kotlin.js.nativeFill' call
  // Inline function 'kotlin.js.asDynamic' call
  _this__u8e3s4.fill(null, fromIndex, toIndex);
}
function copyOfUninitializedElements(_this__u8e3s4, newSize) {
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  return copyOf_0(_this__u8e3s4, newSize);
}
function resetAt(_this__u8e3s4, index) {
  // Inline function 'kotlin.js.unsafeCast' call
  // Inline function 'kotlin.js.asDynamic' call
  _this__u8e3s4[index] = null;
}
var ArrayList$Companion$instance;
function ArrayList$Companion$getInstance() {
  ArrayList$static_init();
  return ArrayList$Companion$instance;
}
var ArrayList$static_init_state;
function ArrayList$static_init() {
  var state = ArrayList$static_init_state;
  if (!state)
    return Unit$instance;
  if (state === 2) {
    staticInitializationFailureWithClassName(ArrayList);
  }
  ArrayList$static_init_state = 0;
  try {
    if (ArrayList$Companion$instance == null)
      new ArrayList$Companion();
  } catch ($p) {
    var reason = $p;
    ArrayList$static_init_state = 2;
    staticInitializationFailure(reason);
  }
}
function ArrayList$Companion() {
  ArrayList$Companion$instance = this;
  // Inline function 'kotlin.also' call
  var this_0 = ArrayList$ArrayList_init_$Create$_0(0);
  this_0.n_1 = true;
  this.r3_1 = this_0;
}
function ArrayList$ArrayList_init_$Init$($this) {
  ArrayList$static_init();
  // Inline function 'kotlin.emptyArray' call
  var tmp$ret$0 = [];
  ArrayList.call($this, tmp$ret$0);
  return $this;
}
function ArrayList$ArrayList_init_$Create$() {
  return ArrayList$ArrayList_init_$Init$(objectCreate(protoOf(ArrayList)));
}
function ArrayList$ArrayList_init_$Init$_0(initialCapacity, $this) {
  ArrayList$static_init();
  // Inline function 'kotlin.emptyArray' call
  var tmp$ret$0 = [];
  ArrayList.call($this, tmp$ret$0);
  // Inline function 'kotlin.require' call
  if (!(initialCapacity >= 0)) {
    var message = 'Negative initial capacity: ' + initialCapacity;
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  return $this;
}
function ArrayList$ArrayList_init_$Create$_0(initialCapacity) {
  return ArrayList$ArrayList_init_$Init$_0(initialCapacity, objectCreate(protoOf(ArrayList)));
}
function ArrayList$ArrayList_init_$Init$_1(elements, $this) {
  ArrayList$static_init();
  // Inline function 'kotlin.collections.toTypedArray' call
  var tmp$ret$0 = copyToArray(elements);
  ArrayList.call($this, tmp$ret$0);
  return $this;
}
function ArrayList$ArrayList_init_$Create$_1(elements) {
  return ArrayList$ArrayList_init_$Init$_1(elements, objectCreate(protoOf(ArrayList)));
}
function ArrayList$increaseLength($this, amount) {
  var previous = $this.i();
  // Inline function 'kotlin.js.asDynamic' call
  $this.m_1.length = $this.i() + amount | 0;
  return previous;
}
function ArrayList$rangeCheck($this, index) {
  // Inline function 'kotlin.apply' call
  AbstractList$Companion$instance.y2(index, $this.i());
  return index;
}
function ArrayList$insertionRangeCheck($this, index) {
  // Inline function 'kotlin.apply' call
  AbstractList$Companion$instance.p2(index, $this.i());
  return index;
}
function ArrayList(array) {
  ArrayList$Companion$getInstance();
  ArrayList$static_init();
  AbstractMutableList.call(this);
  this.m_1 = array;
  this.n_1 = false;
}
protoOf(ArrayList).s3 = function () {
  this.c2();
  this.n_1 = true;
  return this.i() > 0 ? this : ArrayList$Companion$getInstance().r3_1;
};
protoOf(ArrayList).i = function () {
  return this.m_1.length;
};
protoOf(ArrayList).j = function (index) {
  return this.m_1[ArrayList$rangeCheck(this, index)];
};
protoOf(ArrayList).a2 = function (index, element) {
  this.c2();
  ArrayList$rangeCheck(this, index);
  // Inline function 'kotlin.apply' call
  var this_0 = this.m_1[index];
  this.m_1[index] = element;
  return this_0;
};
protoOf(ArrayList).e = function (element) {
  this.c2();
  // Inline function 'kotlin.js.asDynamic' call
  this.m_1.push(element);
  this.i2_1 = this.i2_1 + 1 | 0;
  return true;
};
protoOf(ArrayList).x2 = function (index, element) {
  this.c2();
  // Inline function 'kotlin.js.asDynamic' call
  this.m_1.splice(ArrayList$insertionRangeCheck(this, index), 0, element);
  this.i2_1 = this.i2_1 + 1 | 0;
};
protoOf(ArrayList).o = function (elements) {
  this.c2();
  if (elements.k())
    return false;
  var offset = ArrayList$increaseLength(this, elements.i());
  // Inline function 'kotlin.collections.forEachIndexed' call
  var index = 0;
  var _iterator__ex2g4s = elements.f();
  while (_iterator__ex2g4s.g()) {
    var item = _iterator__ex2g4s.h();
    var _unary__edvuaz = index;
    index = _unary__edvuaz + 1 | 0;
    var index_0 = checkIndexOverflow(_unary__edvuaz);
    this.m_1[offset + index_0 | 0] = item;
  }
  this.i2_1 = this.i2_1 + 1 | 0;
  return true;
};
protoOf(ArrayList).j2 = function (index) {
  this.c2();
  ArrayList$rangeCheck(this, index);
  this.i2_1 = this.i2_1 + 1 | 0;
  var tmp;
  if (index === get_lastIndex(this)) {
    // Inline function 'kotlin.js.asDynamic' call
    tmp = this.m_1.pop();
  } else {
    // Inline function 'kotlin.js.asDynamic' call
    tmp = this.m_1.splice(index, 1)[0];
  }
  return tmp;
};
protoOf(ArrayList).z2 = function (fromIndex, toIndex) {
  this.c2();
  this.i2_1 = this.i2_1 + 1 | 0;
  // Inline function 'kotlin.js.asDynamic' call
  this.m_1.splice(fromIndex, toIndex - fromIndex | 0);
};
protoOf(ArrayList).e2 = function () {
  this.c2();
  // Inline function 'kotlin.emptyArray' call
  this.m_1 = [];
  this.i2_1 = this.i2_1 + 1 | 0;
};
protoOf(ArrayList).q = function (element) {
  return indexOf(this.m_1, element);
};
protoOf(ArrayList).toString = function () {
  return arrayToString(this.m_1);
};
protoOf(ArrayList).t3 = function () {
  return [].slice.call(this.m_1);
};
protoOf(ArrayList).toArray = function () {
  return this.t3();
};
protoOf(ArrayList).c2 = function () {
  if (this.n_1)
    throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$();
};
function HashMap$HashMap_init_$Init$(internalMap, $this) {
  AbstractMutableMap.call($this);
  HashMap.call($this);
  $this.y3_1 = internalMap;
  return $this;
}
function HashMap$HashMap_init_$Init$_0($this) {
  HashMap$HashMap_init_$Init$(InternalHashMap$InternalHashMap_init_$Create$(), $this);
  return $this;
}
function HashMap$HashMap_init_$Create$() {
  return HashMap$HashMap_init_$Init$_0(objectCreate(protoOf(HashMap)));
}
function HashMap$HashMap_init_$Init$_1(initialCapacity, loadFactor, $this) {
  HashMap$HashMap_init_$Init$(InternalHashMap$InternalHashMap_init_$Create$_2(initialCapacity, loadFactor), $this);
  return $this;
}
function HashMap$HashMap_init_$Init$_2(initialCapacity, $this) {
  HashMap$HashMap_init_$Init$_1(initialCapacity, 1.0, $this);
  return $this;
}
function HashMap$HashMap_init_$Init$_3(original, $this) {
  HashMap$HashMap_init_$Init$(InternalHashMap$InternalHashMap_init_$Create$_1(original), $this);
  return $this;
}
protoOf(HashMap).e2 = function () {
  this.y3_1.e2();
};
protoOf(HashMap).k1 = function (key) {
  return this.y3_1.a4(key);
};
protoOf(HashMap).l1 = function (value) {
  return this.y3_1.l1(value);
};
protoOf(HashMap).g3 = function () {
  return new HashMapKeys(this.y3_1);
};
protoOf(HashMap).h3 = function () {
  return new HashMapValues(this.y3_1);
};
protoOf(HashMap).n1 = function () {
  var tmp0_elvis_lhs = this.z3_1;
  var tmp;
  if (tmp0_elvis_lhs == null) {
    // Inline function 'kotlin.also' call
    var this_0 = new HashMapEntrySet(this.y3_1);
    this.z3_1 = this_0;
    tmp = this_0;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  return tmp;
};
protoOf(HashMap).m1 = function (key) {
  return this.y3_1.m1(key);
};
protoOf(HashMap).k3 = function (key, value) {
  return this.y3_1.k3(key, value);
};
protoOf(HashMap).l3 = function (key) {
  return this.y3_1.l3(key);
};
protoOf(HashMap).i = function () {
  return this.y3_1.i();
};
function HashMap() {
  this.z3_1 = null;
}
function HashMapKeys(backing) {
  AbstractMutableSet.call(this);
  this.b4_1 = backing;
}
protoOf(HashMapKeys).i = function () {
  return this.b4_1.i();
};
protoOf(HashMapKeys).k = function () {
  return this.b4_1.i() === 0;
};
protoOf(HashMapKeys).p = function (element) {
  return this.b4_1.a4(element);
};
protoOf(HashMapKeys).e2 = function () {
  return this.b4_1.e2();
};
protoOf(HashMapKeys).e = function (element) {
  throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$();
};
protoOf(HashMapKeys).o = function (elements) {
  throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$();
};
protoOf(HashMapKeys).b2 = function (element) {
  return this.b4_1.c4(element);
};
protoOf(HashMapKeys).f = function () {
  return this.b4_1.d4();
};
protoOf(HashMapKeys).c2 = function () {
  return this.b4_1.e4();
};
function HashMapValues(backing) {
  AbstractMutableCollection.call(this);
  this.f4_1 = backing;
}
protoOf(HashMapValues).i = function () {
  return this.f4_1.i();
};
protoOf(HashMapValues).k = function () {
  return this.f4_1.i() === 0;
};
protoOf(HashMapValues).g4 = function (element) {
  return this.f4_1.l1(element);
};
protoOf(HashMapValues).p = function (element) {
  if (!true)
    return false;
  return this.g4(element);
};
protoOf(HashMapValues).h4 = function (element) {
  throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$();
};
protoOf(HashMapValues).e = function (element) {
  return this.h4(element);
};
protoOf(HashMapValues).i4 = function (elements) {
  throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$();
};
protoOf(HashMapValues).o = function (elements) {
  return this.i4(elements);
};
protoOf(HashMapValues).f = function () {
  return this.f4_1.j4();
};
protoOf(HashMapValues).c2 = function () {
  return this.f4_1.e4();
};
function HashMapEntrySet(backing) {
  HashMapEntrySetBase.call(this, backing);
}
protoOf(HashMapEntrySet).f = function () {
  return this.l4_1.m4();
};
function HashMapEntrySetBase(backing) {
  AbstractMutableSet.call(this);
  this.l4_1 = backing;
}
protoOf(HashMapEntrySetBase).i = function () {
  return this.l4_1.i();
};
protoOf(HashMapEntrySetBase).k = function () {
  return this.l4_1.i() === 0;
};
protoOf(HashMapEntrySetBase).n4 = function (element) {
  return this.l4_1.q4(element);
};
protoOf(HashMapEntrySetBase).p = function (element) {
  if (!(!(element == null) && isInterface(element, Map$Entry)))
    return false;
  var tmp = ensureNotNull(element);
  return this.n4(isInterface(tmp, Map$Entry) ? tmp : THROW_CCE());
};
protoOf(HashMapEntrySetBase).e2 = function () {
  return this.l4_1.e2();
};
protoOf(HashMapEntrySetBase).o4 = function (element) {
  throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$();
};
protoOf(HashMapEntrySetBase).e = function (element) {
  var tmp = ensureNotNull(element);
  return this.o4(isInterface(tmp, Map$Entry) ? tmp : THROW_CCE());
};
protoOf(HashMapEntrySetBase).o = function (elements) {
  throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$();
};
protoOf(HashMapEntrySetBase).p4 = function (element) {
  return this.l4_1.r4(element);
};
protoOf(HashMapEntrySetBase).b2 = function (element) {
  if (!(!(element == null) && isInterface(element, Map$Entry)))
    return false;
  var tmp = ensureNotNull(element);
  return this.p4(isInterface(tmp, Map$Entry) ? tmp : THROW_CCE());
};
protoOf(HashMapEntrySetBase).f1 = function (elements) {
  return this.l4_1.s4(elements);
};
protoOf(HashMapEntrySetBase).c2 = function () {
  return this.l4_1.e4();
};
function HashMapKeysDefault$iterator$1($entryIterator) {
  this.t4_1 = $entryIterator;
}
protoOf(HashMapKeysDefault$iterator$1).g = function () {
  return this.t4_1.g();
};
protoOf(HashMapKeysDefault$iterator$1).h = function () {
  return this.t4_1.h().i1();
};
protoOf(HashMapKeysDefault$iterator$1).d2 = function () {
  return this.t4_1.d2();
};
function HashMapKeysDefault(backingMap) {
  AbstractMutableSet.call(this);
  this.u4_1 = backingMap;
}
protoOf(HashMapKeysDefault).v4 = function (element) {
  throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$_0('Add is not supported on keys');
};
protoOf(HashMapKeysDefault).e = function (element) {
  return this.v4(element);
};
protoOf(HashMapKeysDefault).e2 = function () {
  return this.u4_1.e2();
};
protoOf(HashMapKeysDefault).a4 = function (element) {
  return this.u4_1.k1(element);
};
protoOf(HashMapKeysDefault).p = function (element) {
  if (!true)
    return false;
  return this.a4(element);
};
protoOf(HashMapKeysDefault).f = function () {
  var entryIterator = this.u4_1.n1().f();
  return new HashMapKeysDefault$iterator$1(entryIterator);
};
protoOf(HashMapKeysDefault).l3 = function (element) {
  this.c2();
  if (this.u4_1.k1(element)) {
    this.u4_1.l3(element);
    return true;
  }
  return false;
};
protoOf(HashMapKeysDefault).b2 = function (element) {
  if (!true)
    return false;
  return this.l3(element);
};
protoOf(HashMapKeysDefault).i = function () {
  return this.u4_1.i();
};
protoOf(HashMapKeysDefault).c2 = function () {
  return this.u4_1.c2();
};
function HashMapValuesDefault$iterator$1($entryIterator) {
  this.w4_1 = $entryIterator;
}
protoOf(HashMapValuesDefault$iterator$1).g = function () {
  return this.w4_1.g();
};
protoOf(HashMapValuesDefault$iterator$1).h = function () {
  return this.w4_1.h().j1();
};
protoOf(HashMapValuesDefault$iterator$1).d2 = function () {
  return this.w4_1.d2();
};
function HashMapValuesDefault(backingMap) {
  AbstractMutableCollection.call(this);
  this.x4_1 = backingMap;
}
protoOf(HashMapValuesDefault).h4 = function (element) {
  throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$_0('Add is not supported on values');
};
protoOf(HashMapValuesDefault).e = function (element) {
  return this.h4(element);
};
protoOf(HashMapValuesDefault).g4 = function (element) {
  return this.x4_1.l1(element);
};
protoOf(HashMapValuesDefault).p = function (element) {
  if (!true)
    return false;
  return this.g4(element);
};
protoOf(HashMapValuesDefault).f = function () {
  var entryIterator = this.x4_1.n1().f();
  return new HashMapValuesDefault$iterator$1(entryIterator);
};
protoOf(HashMapValuesDefault).i = function () {
  return this.x4_1.i();
};
protoOf(HashMapValuesDefault).c2 = function () {
  return this.x4_1.c2();
};
function HashSet$HashSet_init_$Init$(map, $this) {
  AbstractMutableSet.call($this);
  HashSet.call($this);
  $this.y4_1 = map;
  return $this;
}
function HashSet$HashSet_init_$Init$_0($this) {
  HashSet$HashSet_init_$Init$(InternalHashMap$InternalHashMap_init_$Create$(), $this);
  return $this;
}
function HashSet$HashSet_init_$Create$() {
  return HashSet$HashSet_init_$Init$_0(objectCreate(protoOf(HashSet)));
}
function HashSet$HashSet_init_$Init$_1(elements, $this) {
  HashSet$HashSet_init_$Init$(InternalHashMap$InternalHashMap_init_$Create$_0(elements.i()), $this);
  var _iterator__ex2g4s = elements.f();
  while (_iterator__ex2g4s.g()) {
    var element = _iterator__ex2g4s.h();
    $this.y4_1.k3(element, true);
  }
  return $this;
}
function HashSet$HashSet_init_$Init$_2(initialCapacity, loadFactor, $this) {
  HashSet$HashSet_init_$Init$(InternalHashMap$InternalHashMap_init_$Create$_2(initialCapacity, loadFactor), $this);
  return $this;
}
function HashSet$HashSet_init_$Init$_3(initialCapacity, $this) {
  HashSet$HashSet_init_$Init$_2(initialCapacity, 1.0, $this);
  return $this;
}
function HashSet$HashSet_init_$Create$_0(initialCapacity) {
  return HashSet$HashSet_init_$Init$_3(initialCapacity, objectCreate(protoOf(HashSet)));
}
protoOf(HashSet).e = function (element) {
  return this.y4_1.k3(element, true) == null;
};
protoOf(HashSet).e2 = function () {
  this.y4_1.e2();
};
protoOf(HashSet).p = function (element) {
  return this.y4_1.a4(element);
};
protoOf(HashSet).k = function () {
  return this.y4_1.i() === 0;
};
protoOf(HashSet).f = function () {
  return this.y4_1.d4();
};
protoOf(HashSet).b2 = function (element) {
  return !(this.y4_1.l3(element) == null);
};
protoOf(HashSet).i = function () {
  return this.y4_1.i();
};
function HashSet() {
}
var InternalHashMap$Companion$instance;
function InternalHashMap$Companion$computeHashSize($this, capacity) {
  return takeHighestOneBit(imul_0(coerceAtLeast(capacity, 1), 3));
}
function InternalHashMap$Companion$computeShift($this, hashSize) {
  // Inline function 'kotlin.countLeadingZeroBits' call
  return clz32(hashSize) + 1 | 0;
}
function InternalHashMap$EntryRef$checkForComodification($this) {
  if (!($this.j5_1.g5_1 === $this.l5_1))
    throw ConcurrentModificationException$ConcurrentModificationException_init_$Create$_0('The backing map has been modified after this entry was obtained.');
}
function InternalHashMap$InternalHashMap_init_$Init$($this) {
  InternalHashMap$InternalHashMap_init_$Init$_0(8, $this);
  return $this;
}
function InternalHashMap$InternalHashMap_init_$Create$() {
  return InternalHashMap$InternalHashMap_init_$Init$(objectCreate(protoOf(InternalHashMap)));
}
function InternalHashMap$InternalHashMap_init_$Init$_0(initialCapacity, $this) {
  InternalHashMap.call($this, arrayOfUninitializedElements(initialCapacity), null, new Int32Array(initialCapacity), new Int32Array(InternalHashMap$Companion$computeHashSize(InternalHashMap$Companion$instance, initialCapacity)), 2, 0);
  return $this;
}
function InternalHashMap$InternalHashMap_init_$Create$_0(initialCapacity) {
  return InternalHashMap$InternalHashMap_init_$Init$_0(initialCapacity, objectCreate(protoOf(InternalHashMap)));
}
function InternalHashMap$InternalHashMap_init_$Init$_1(original, $this) {
  InternalHashMap$InternalHashMap_init_$Init$_0(original.i(), $this);
  $this.m5(original);
  return $this;
}
function InternalHashMap$InternalHashMap_init_$Create$_1(original) {
  return InternalHashMap$InternalHashMap_init_$Init$_1(original, objectCreate(protoOf(InternalHashMap)));
}
function InternalHashMap$InternalHashMap_init_$Init$_2(initialCapacity, loadFactor, $this) {
  InternalHashMap$InternalHashMap_init_$Init$_0(initialCapacity, $this);
  // Inline function 'kotlin.require' call
  if (!(loadFactor > 0)) {
    var message = 'Non-positive load factor: ' + loadFactor;
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  return $this;
}
function InternalHashMap$InternalHashMap_init_$Create$_2(initialCapacity, loadFactor) {
  return InternalHashMap$InternalHashMap_init_$Init$_2(initialCapacity, loadFactor, objectCreate(protoOf(InternalHashMap)));
}
function InternalHashMap$_get_capacity__buo70k($this) {
  return $this.z4_1.length;
}
function InternalHashMap$_get_hashSize__jh291t($this) {
  return $this.c5_1.length;
}
function InternalHashMap$registerModification($this) {
  $this.g5_1 = $this.g5_1 + 1 | 0;
}
function InternalHashMap$ensureExtraCapacity($this, n) {
  if (InternalHashMap$shouldCompact($this, n)) {
    InternalHashMap$compact($this, true);
  } else {
    InternalHashMap$ensureCapacity($this, $this.e5_1 + n | 0);
  }
}
function InternalHashMap$shouldCompact($this, extraCapacity) {
  var spareCapacity = InternalHashMap$_get_capacity__buo70k($this) - $this.e5_1 | 0;
  var gaps = $this.e5_1 - $this.i() | 0;
  return spareCapacity < extraCapacity && (gaps + spareCapacity | 0) >= extraCapacity && gaps >= (InternalHashMap$_get_capacity__buo70k($this) / 4 | 0);
}
function InternalHashMap$ensureCapacity($this, minCapacity) {
  if (minCapacity < 0)
    throw RuntimeException$RuntimeException_init_$Create$_0('too many elements');
  if (minCapacity > InternalHashMap$_get_capacity__buo70k($this)) {
    var newSize = AbstractList$Companion$instance.n5(InternalHashMap$_get_capacity__buo70k($this), minCapacity);
    $this.z4_1 = copyOfUninitializedElements($this.z4_1, newSize);
    var tmp0_safe_receiver = $this.a5_1;
    $this.a5_1 = tmp0_safe_receiver == null ? null : copyOfUninitializedElements(tmp0_safe_receiver, newSize);
    $this.b5_1 = copyOf($this.b5_1, newSize);
    var newHashSize = InternalHashMap$Companion$computeHashSize(InternalHashMap$Companion$instance, newSize);
    if (newHashSize > InternalHashMap$_get_hashSize__jh291t($this)) {
      InternalHashMap$rehash($this, newHashSize);
    }
  }
}
function InternalHashMap$allocateValuesArray($this) {
  var curValuesArray = $this.a5_1;
  if (!(curValuesArray == null))
    return curValuesArray;
  var newValuesArray = arrayOfUninitializedElements(InternalHashMap$_get_capacity__buo70k($this));
  $this.a5_1 = newValuesArray;
  return newValuesArray;
}
function InternalHashMap$hash($this, key) {
  return key == null ? 0 : imul_0(hashCode_0(key), -1640531527) >>> $this.f5_1 | 0;
}
function InternalHashMap$compact($this, updateHashArray) {
  var i = 0;
  var j = 0;
  var valuesArray = $this.a5_1;
  while (i < $this.e5_1) {
    var hash = $this.b5_1[i];
    if (hash >= 0) {
      $this.z4_1[j] = $this.z4_1[i];
      if (!(valuesArray == null)) {
        valuesArray[j] = valuesArray[i];
      }
      if (updateHashArray) {
        $this.b5_1[j] = hash;
        $this.c5_1[hash] = j + 1 | 0;
      }
      j = j + 1 | 0;
    }
    i = i + 1 | 0;
  }
  resetRange($this.z4_1, j, $this.e5_1);
  if (valuesArray == null)
    null;
  else {
    resetRange(valuesArray, j, $this.e5_1);
  }
  $this.e5_1 = j;
}
function InternalHashMap$rehash($this, newHashSize) {
  InternalHashMap$registerModification($this);
  if ($this.e5_1 > $this.h5_1) {
    InternalHashMap$compact($this, false);
  }
  $this.c5_1 = new Int32Array(newHashSize);
  $this.f5_1 = InternalHashMap$Companion$computeShift(InternalHashMap$Companion$instance, newHashSize);
  var i = 0;
  while (i < $this.e5_1) {
    var _unary__edvuaz = i;
    i = _unary__edvuaz + 1 | 0;
    if (!InternalHashMap$putRehash($this, _unary__edvuaz)) {
      throw IllegalStateException$IllegalStateException_init_$Create$_0('This cannot happen with fixed magic multiplier and grow-only hash array. Have object hashCodes changed?');
    }
  }
}
function InternalHashMap$putRehash($this, i) {
  var hash = InternalHashMap$hash($this, $this.z4_1[i]);
  var probesLeft = $this.d5_1;
  while (true) {
    var index = $this.c5_1[hash];
    if (index === 0) {
      $this.c5_1[hash] = i + 1 | 0;
      $this.b5_1[i] = hash;
      return true;
    }
    probesLeft = probesLeft - 1 | 0;
    if (probesLeft < 0)
      return false;
    var _unary__edvuaz = hash;
    hash = _unary__edvuaz - 1 | 0;
    if (_unary__edvuaz === 0)
      hash = InternalHashMap$_get_hashSize__jh291t($this) - 1 | 0;
  }
}
function InternalHashMap$findKey($this, key) {
  var hash = InternalHashMap$hash($this, key);
  var probesLeft = $this.d5_1;
  while (true) {
    var index = $this.c5_1[hash];
    if (index === 0)
      return -1;
    if (equals($this.z4_1[index - 1 | 0], key))
      return index - 1 | 0;
    probesLeft = probesLeft - 1 | 0;
    if (probesLeft < 0)
      return -1;
    var _unary__edvuaz = hash;
    hash = _unary__edvuaz - 1 | 0;
    if (_unary__edvuaz === 0)
      hash = InternalHashMap$_get_hashSize__jh291t($this) - 1 | 0;
  }
}
function InternalHashMap$findValue($this, value) {
  var i = $this.e5_1;
  $l$loop: while (true) {
    i = i - 1 | 0;
    if (!(i >= 0)) {
      break $l$loop;
    }
    if ($this.b5_1[i] >= 0 && equals(ensureNotNull($this.a5_1)[i], value))
      return i;
  }
  return -1;
}
function InternalHashMap$addKey($this, key) {
  $this.e4();
  retry: while (true) {
    var hash = InternalHashMap$hash($this, key);
    var tentativeMaxProbeDistance = coerceAtMost(imul_0($this.d5_1, 2), InternalHashMap$_get_hashSize__jh291t($this) / 2 | 0);
    var probeDistance = 0;
    while (true) {
      var index = $this.c5_1[hash];
      if (index === 0) {
        if ($this.e5_1 >= InternalHashMap$_get_capacity__buo70k($this)) {
          InternalHashMap$ensureExtraCapacity($this, 1);
          continue retry;
        }
        var _unary__edvuaz = $this.e5_1;
        $this.e5_1 = _unary__edvuaz + 1 | 0;
        var putIndex = _unary__edvuaz;
        $this.z4_1[putIndex] = key;
        $this.b5_1[putIndex] = hash;
        $this.c5_1[hash] = putIndex + 1 | 0;
        $this.h5_1 = $this.h5_1 + 1 | 0;
        InternalHashMap$registerModification($this);
        if (probeDistance > $this.d5_1)
          $this.d5_1 = probeDistance;
        return putIndex;
      }
      if (equals($this.z4_1[index - 1 | 0], key)) {
        return -index | 0;
      }
      probeDistance = probeDistance + 1 | 0;
      if (probeDistance > tentativeMaxProbeDistance) {
        InternalHashMap$rehash($this, imul_0(InternalHashMap$_get_hashSize__jh291t($this), 2));
        continue retry;
      }
      var _unary__edvuaz_0 = hash;
      hash = _unary__edvuaz_0 - 1 | 0;
      if (_unary__edvuaz_0 === 0)
        hash = InternalHashMap$_get_hashSize__jh291t($this) - 1 | 0;
    }
  }
}
function InternalHashMap$removeEntryAt($this, index) {
  resetAt($this.z4_1, index);
  var tmp0_safe_receiver = $this.a5_1;
  if (tmp0_safe_receiver == null)
    null;
  else {
    resetAt(tmp0_safe_receiver, index);
  }
  InternalHashMap$removeHashAt($this, $this.b5_1[index]);
  $this.b5_1[index] = -1;
  $this.h5_1 = $this.h5_1 - 1 | 0;
  InternalHashMap$registerModification($this);
}
function InternalHashMap$removeHashAt($this, removedHash) {
  var hash = removedHash;
  var hole = removedHash;
  var probeDistance = 0;
  while (true) {
    var _unary__edvuaz = hash;
    hash = _unary__edvuaz - 1 | 0;
    if (_unary__edvuaz === 0)
      hash = InternalHashMap$_get_hashSize__jh291t($this) - 1 | 0;
    var index = $this.c5_1[hash];
    probeDistance = probeDistance + 1 | 0;
    if (probeDistance > $this.d5_1) {
      $this.c5_1[hole] = 0;
      return Unit$instance;
    }
    if (index === 0) {
      $this.c5_1[hole] = 0;
      return Unit$instance;
    }
    var otherHash = InternalHashMap$hash($this, $this.z4_1[index - 1 | 0]);
    if (((otherHash - hash | 0) & (InternalHashMap$_get_hashSize__jh291t($this) - 1 | 0)) >= probeDistance) {
      $this.c5_1[hole] = index;
      $this.b5_1[index - 1 | 0] = hole;
      hole = hash;
      probeDistance = 0;
    }
  }
}
function InternalHashMap$contentEquals($this, other) {
  return $this.h5_1 === other.i() && $this.s4(other.n1());
}
function InternalHashMap$putEntry($this, entry) {
  var index = InternalHashMap$addKey($this, entry.i1());
  var valuesArray = InternalHashMap$allocateValuesArray($this);
  if (index >= 0) {
    valuesArray[index] = entry.j1();
    return true;
  }
  var oldValue = valuesArray[(-index | 0) - 1 | 0];
  if (!equals(entry.j1(), oldValue)) {
    valuesArray[(-index | 0) - 1 | 0] = entry.j1();
    return true;
  }
  return false;
}
function InternalHashMap$putAllEntries($this, from) {
  if (from.k())
    return false;
  InternalHashMap$ensureExtraCapacity($this, from.i());
  var it = from.f();
  var updated = false;
  while (it.g()) {
    if (InternalHashMap$putEntry($this, it.h()))
      updated = true;
  }
  return updated;
}
function InternalHashMap$Companion() {
  this.o5_1 = -1640531527;
  this.p5_1 = 8;
  this.q5_1 = 2;
  this.r5_1 = -1;
}
function InternalHashMap$Itr(map) {
  this.s5_1 = map;
  this.t5_1 = 0;
  this.u5_1 = -1;
  this.v5_1 = this.s5_1.g5_1;
  this.w5();
}
protoOf(InternalHashMap$Itr).w5 = function () {
  while (this.t5_1 < this.s5_1.e5_1 && this.s5_1.b5_1[this.t5_1] < 0) {
    this.t5_1 = this.t5_1 + 1 | 0;
  }
};
protoOf(InternalHashMap$Itr).g = function () {
  return this.t5_1 < this.s5_1.e5_1;
};
protoOf(InternalHashMap$Itr).d2 = function () {
  this.x5();
  // Inline function 'kotlin.check' call
  if (!!(this.u5_1 === -1)) {
    var message = 'Call next() before removing element from the iterator.';
    throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message));
  }
  this.s5_1.e4();
  InternalHashMap$removeEntryAt(this.s5_1, this.u5_1);
  this.u5_1 = -1;
  this.v5_1 = this.s5_1.g5_1;
};
protoOf(InternalHashMap$Itr).x5 = function () {
  if (!(this.s5_1.g5_1 === this.v5_1))
    throw ConcurrentModificationException$ConcurrentModificationException_init_$Create$();
};
function InternalHashMap$KeysItr(map) {
  InternalHashMap$Itr.call(this, map);
}
protoOf(InternalHashMap$KeysItr).h = function () {
  this.x5();
  if (this.t5_1 >= this.s5_1.e5_1)
    throw NoSuchElementException$NoSuchElementException_init_$Create$();
  var _unary__edvuaz = this.t5_1;
  this.t5_1 = _unary__edvuaz + 1 | 0;
  this.u5_1 = _unary__edvuaz;
  var result = this.s5_1.z4_1[this.u5_1];
  this.w5();
  return result;
};
function InternalHashMap$ValuesItr(map) {
  InternalHashMap$Itr.call(this, map);
}
protoOf(InternalHashMap$ValuesItr).h = function () {
  this.x5();
  if (this.t5_1 >= this.s5_1.e5_1)
    throw NoSuchElementException$NoSuchElementException_init_$Create$();
  var _unary__edvuaz = this.t5_1;
  this.t5_1 = _unary__edvuaz + 1 | 0;
  this.u5_1 = _unary__edvuaz;
  var result = ensureNotNull(this.s5_1.a5_1)[this.u5_1];
  this.w5();
  return result;
};
function InternalHashMap$EntriesItr(map) {
  InternalHashMap$Itr.call(this, map);
}
protoOf(InternalHashMap$EntriesItr).h = function () {
  this.x5();
  if (this.t5_1 >= this.s5_1.e5_1)
    throw NoSuchElementException$NoSuchElementException_init_$Create$();
  var _unary__edvuaz = this.t5_1;
  this.t5_1 = _unary__edvuaz + 1 | 0;
  this.u5_1 = _unary__edvuaz;
  var result = new InternalHashMap$EntryRef(this.s5_1, this.u5_1);
  this.w5();
  return result;
};
protoOf(InternalHashMap$EntriesItr).k6 = function () {
  if (this.t5_1 >= this.s5_1.e5_1)
    throw NoSuchElementException$NoSuchElementException_init_$Create$();
  var _unary__edvuaz = this.t5_1;
  this.t5_1 = _unary__edvuaz + 1 | 0;
  this.u5_1 = _unary__edvuaz;
  // Inline function 'kotlin.hashCode' call
  var tmp0_safe_receiver = this.s5_1.z4_1[this.u5_1];
  var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : hashCode_0(tmp0_safe_receiver);
  var tmp = tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs;
  // Inline function 'kotlin.hashCode' call
  var tmp0_safe_receiver_0 = ensureNotNull(this.s5_1.a5_1)[this.u5_1];
  var tmp1_elvis_lhs_0 = tmp0_safe_receiver_0 == null ? null : hashCode_0(tmp0_safe_receiver_0);
  var result = tmp ^ (tmp1_elvis_lhs_0 == null ? 0 : tmp1_elvis_lhs_0);
  this.w5();
  return result;
};
protoOf(InternalHashMap$EntriesItr).l6 = function (sb) {
  if (this.t5_1 >= this.s5_1.e5_1)
    throw NoSuchElementException$NoSuchElementException_init_$Create$();
  var _unary__edvuaz = this.t5_1;
  this.t5_1 = _unary__edvuaz + 1 | 0;
  this.u5_1 = _unary__edvuaz;
  var key = this.s5_1.z4_1[this.u5_1];
  if (equals(key, this.s5_1))
    sb.o6('(this Map)');
  else
    sb.n6(key);
  sb.p6(Char$__init__impl__fq95zl(61));
  var value = ensureNotNull(this.s5_1.a5_1)[this.u5_1];
  if (equals(value, this.s5_1))
    sb.o6('(this Map)');
  else
    sb.n6(value);
  this.w5();
};
function InternalHashMap$EntryRef(map, index) {
  this.j5_1 = map;
  this.k5_1 = index;
  this.l5_1 = this.j5_1.g5_1;
}
protoOf(InternalHashMap$EntryRef).i1 = function () {
  InternalHashMap$EntryRef$checkForComodification(this);
  return this.j5_1.z4_1[this.k5_1];
};
protoOf(InternalHashMap$EntryRef).j1 = function () {
  InternalHashMap$EntryRef$checkForComodification(this);
  return ensureNotNull(this.j5_1.a5_1)[this.k5_1];
};
protoOf(InternalHashMap$EntryRef).equals = function (other) {
  var tmp;
  var tmp_0;
  if (!(other == null) && isInterface(other, Map$Entry)) {
    tmp_0 = equals(other.i1(), this.i1());
  } else {
    tmp_0 = false;
  }
  if (tmp_0) {
    tmp = equals(other.j1(), this.j1());
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(InternalHashMap$EntryRef).hashCode = function () {
  // Inline function 'kotlin.hashCode' call
  var tmp0_safe_receiver = this.i1();
  var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : hashCode_0(tmp0_safe_receiver);
  var tmp = tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs;
  // Inline function 'kotlin.hashCode' call
  var tmp0_safe_receiver_0 = this.j1();
  var tmp1_elvis_lhs_0 = tmp0_safe_receiver_0 == null ? null : hashCode_0(tmp0_safe_receiver_0);
  return tmp ^ (tmp1_elvis_lhs_0 == null ? 0 : tmp1_elvis_lhs_0);
};
protoOf(InternalHashMap$EntryRef).toString = function () {
  return toString_0(this.i1()) + '=' + toString_0(this.j1());
};
function InternalHashMap(keysArray, valuesArray, presenceArray, hashArray, maxProbeDistance, length) {
  this.z4_1 = keysArray;
  this.a5_1 = valuesArray;
  this.b5_1 = presenceArray;
  this.c5_1 = hashArray;
  this.d5_1 = maxProbeDistance;
  this.e5_1 = length;
  this.f5_1 = InternalHashMap$Companion$computeShift(InternalHashMap$Companion$instance, InternalHashMap$_get_hashSize__jh291t(this));
  this.g5_1 = 0;
  this.h5_1 = 0;
  this.i5_1 = false;
}
protoOf(InternalHashMap).i = function () {
  return this.h5_1;
};
protoOf(InternalHashMap).l1 = function (value) {
  return InternalHashMap$findValue(this, value) >= 0;
};
protoOf(InternalHashMap).m1 = function (key) {
  var index = InternalHashMap$findKey(this, key);
  if (index < 0)
    return null;
  return ensureNotNull(this.a5_1)[index];
};
protoOf(InternalHashMap).a4 = function (key) {
  return InternalHashMap$findKey(this, key) >= 0;
};
protoOf(InternalHashMap).k3 = function (key, value) {
  var index = InternalHashMap$addKey(this, key);
  var valuesArray = InternalHashMap$allocateValuesArray(this);
  if (index < 0) {
    var oldValue = valuesArray[(-index | 0) - 1 | 0];
    valuesArray[(-index | 0) - 1 | 0] = value;
    return oldValue;
  } else {
    valuesArray[index] = value;
    return null;
  }
};
protoOf(InternalHashMap).m5 = function (from) {
  this.e4();
  InternalHashMap$putAllEntries(this, from.n1());
};
protoOf(InternalHashMap).l3 = function (key) {
  this.e4();
  var index = InternalHashMap$findKey(this, key);
  if (index < 0)
    return null;
  var oldValue = ensureNotNull(this.a5_1)[index];
  InternalHashMap$removeEntryAt(this, index);
  return oldValue;
};
protoOf(InternalHashMap).e2 = function () {
  this.e4();
  var inductionVariable = 0;
  var last = this.e5_1 - 1 | 0;
  if (inductionVariable <= last)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + 1 | 0;
      var hash = this.b5_1[i];
      if (hash >= 0) {
        this.c5_1[hash] = 0;
        this.b5_1[i] = -1;
      }
    }
     while (!(i === last));
  resetRange(this.z4_1, 0, this.e5_1);
  var tmp0_safe_receiver = this.a5_1;
  if (tmp0_safe_receiver == null)
    null;
  else {
    resetRange(tmp0_safe_receiver, 0, this.e5_1);
  }
  this.h5_1 = 0;
  this.e5_1 = 0;
  InternalHashMap$registerModification(this);
};
protoOf(InternalHashMap).equals = function (other) {
  var tmp;
  if (other === this) {
    tmp = true;
  } else {
    var tmp_0;
    if (!(other == null) && isInterface(other, KtMap)) {
      tmp_0 = InternalHashMap$contentEquals(this, other);
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  }
  return tmp;
};
protoOf(InternalHashMap).hashCode = function () {
  var result = 0;
  var it = this.m4();
  while (it.g()) {
    result = result + it.k6() | 0;
  }
  return result;
};
protoOf(InternalHashMap).toString = function () {
  var sb = StringBuilder$StringBuilder_init_$Create$(2 + imul_0(this.h5_1, 3) | 0);
  sb.o6('{');
  var i = 0;
  var it = this.m4();
  while (it.g()) {
    if (i > 0) {
      sb.o6(', ');
    }
    it.l6(sb);
    i = i + 1 | 0;
  }
  sb.o6('}');
  return sb.toString();
};
protoOf(InternalHashMap).e4 = function () {
  if (this.i5_1)
    throw UnsupportedOperationException$UnsupportedOperationException_init_$Create$();
};
protoOf(InternalHashMap).c4 = function (key) {
  this.e4();
  var index = InternalHashMap$findKey(this, key);
  if (index < 0)
    return false;
  InternalHashMap$removeEntryAt(this, index);
  return true;
};
protoOf(InternalHashMap).q4 = function (entry) {
  var index = InternalHashMap$findKey(this, entry.i1());
  if (index < 0)
    return false;
  return equals(ensureNotNull(this.a5_1)[index], entry.j1());
};
protoOf(InternalHashMap).q6 = function (entry) {
  return this.q4(isInterface(entry, Map$Entry) ? entry : THROW_CCE());
};
protoOf(InternalHashMap).r4 = function (entry) {
  this.e4();
  var index = InternalHashMap$findKey(this, entry.i1());
  if (index < 0)
    return false;
  if (!equals(ensureNotNull(this.a5_1)[index], entry.j1()))
    return false;
  InternalHashMap$removeEntryAt(this, index);
  return true;
};
protoOf(InternalHashMap).d4 = function () {
  return new InternalHashMap$KeysItr(this);
};
protoOf(InternalHashMap).j4 = function () {
  return new InternalHashMap$ValuesItr(this);
};
protoOf(InternalHashMap).m4 = function () {
  return new InternalHashMap$EntriesItr(this);
};
function InternalMap() {
}
function LinkedHashMap$LinkedHashMap_init_$Init$($this) {
  HashMap$HashMap_init_$Init$_0($this);
  LinkedHashMap.call($this);
  return $this;
}
function LinkedHashMap$LinkedHashMap_init_$Create$() {
  return LinkedHashMap$LinkedHashMap_init_$Init$(objectCreate(protoOf(LinkedHashMap)));
}
function LinkedHashMap$LinkedHashMap_init_$Init$_0(initialCapacity, $this) {
  HashMap$HashMap_init_$Init$_2(initialCapacity, $this);
  LinkedHashMap.call($this);
  return $this;
}
function LinkedHashMap$LinkedHashMap_init_$Create$_0(initialCapacity) {
  return LinkedHashMap$LinkedHashMap_init_$Init$_0(initialCapacity, objectCreate(protoOf(LinkedHashMap)));
}
function LinkedHashMap$LinkedHashMap_init_$Init$_1(original, $this) {
  HashMap$HashMap_init_$Init$_3(original, $this);
  LinkedHashMap.call($this);
  return $this;
}
function LinkedHashMap$LinkedHashMap_init_$Create$_1(original) {
  return LinkedHashMap$LinkedHashMap_init_$Init$_1(original, objectCreate(protoOf(LinkedHashMap)));
}
protoOf(LinkedHashMap).c2 = function () {
  return this.y3_1.e4();
};
function LinkedHashMap() {
}
function LinkedHashSet$LinkedHashSet_init_$Init$($this) {
  HashSet$HashSet_init_$Init$_0($this);
  LinkedHashSet.call($this);
  return $this;
}
function LinkedHashSet$LinkedHashSet_init_$Create$() {
  return LinkedHashSet$LinkedHashSet_init_$Init$(objectCreate(protoOf(LinkedHashSet)));
}
function LinkedHashSet$LinkedHashSet_init_$Init$_0(elements, $this) {
  HashSet$HashSet_init_$Init$_1(elements, $this);
  LinkedHashSet.call($this);
  return $this;
}
function LinkedHashSet$LinkedHashSet_init_$Create$_0(elements) {
  return LinkedHashSet$LinkedHashSet_init_$Init$_0(elements, objectCreate(protoOf(LinkedHashSet)));
}
function LinkedHashSet$LinkedHashSet_init_$Init$_1(initialCapacity, loadFactor, $this) {
  HashSet$HashSet_init_$Init$_2(initialCapacity, loadFactor, $this);
  LinkedHashSet.call($this);
  return $this;
}
function LinkedHashSet$LinkedHashSet_init_$Init$_2(initialCapacity, $this) {
  LinkedHashSet$LinkedHashSet_init_$Init$_1(initialCapacity, 1.0, $this);
  return $this;
}
function LinkedHashSet$LinkedHashSet_init_$Create$_1(initialCapacity) {
  return LinkedHashSet$LinkedHashSet_init_$Init$_2(initialCapacity, objectCreate(protoOf(LinkedHashSet)));
}
protoOf(LinkedHashSet).c2 = function () {
  return this.y4_1.e4();
};
function LinkedHashSet() {
}
function fillFrom(src, dst) {
  var srcLen = src.length;
  var dstLen = dst.length;
  var index = 0;
  // Inline function 'kotlin.js.unsafeCast' call
  var arr = dst;
  while (index < srcLen && index < dstLen) {
    var tmp = index;
    var _unary__edvuaz = index;
    index = _unary__edvuaz + 1 | 0;
    arr[tmp] = src[_unary__edvuaz];
  }
  return dst;
}
function arrayCopyResize(source, newSize, defaultValue) {
  // Inline function 'kotlin.js.unsafeCast' call
  var result = source.slice(0, newSize);
  // Inline function 'kotlin.copyArrayType' call
  if (source.$type$ !== undefined) {
    result.$type$ = source.$type$;
  }
  var index = source.length;
  if (newSize > index) {
    // Inline function 'kotlin.js.asDynamic' call
    result.length = newSize;
    while (index < newSize) {
      var _unary__edvuaz = index;
      index = _unary__edvuaz + 1 | 0;
      result[_unary__edvuaz] = defaultValue;
    }
  }
  return result;
}
function lazy(initializer) {
  return new UnsafeLazyImpl(initializer);
}
function KProperty1() {
}
function reset(_this__u8e3s4) {
  _this__u8e3s4.lastIndex = 0;
}
function StringBuilder$StringBuilder_init_$Init$(capacity, $this) {
  StringBuilder$StringBuilder_init_$Init$_0($this);
  return $this;
}
function StringBuilder$StringBuilder_init_$Create$(capacity) {
  return StringBuilder$StringBuilder_init_$Init$(capacity, objectCreate(protoOf(StringBuilder)));
}
function StringBuilder$StringBuilder_init_$Init$_0($this) {
  StringBuilder.call($this, '');
  return $this;
}
function StringBuilder$StringBuilder_init_$Create$_0() {
  return StringBuilder$StringBuilder_init_$Init$_0(objectCreate(protoOf(StringBuilder)));
}
function StringBuilder(content) {
  this.m6_1 = content;
}
protoOf(StringBuilder).a = function () {
  // Inline function 'kotlin.js.asDynamic' call
  return this.m6_1.length;
};
protoOf(StringBuilder).p6 = function (value) {
  this.m6_1 = this.m6_1 + toString(value);
  return this;
};
protoOf(StringBuilder).d = function (value) {
  this.m6_1 = this.m6_1 + toString_0(value);
  return this;
};
protoOf(StringBuilder).n6 = function (value) {
  this.m6_1 = this.m6_1 + toString_0(value);
  return this;
};
protoOf(StringBuilder).o6 = function (value) {
  this.m6_1 = this.m6_1 + (value == null ? 'null' : value);
  return this;
};
protoOf(StringBuilder).toString = function () {
  return this.m6_1;
};
function uppercaseChar(_this__u8e3s4) {
  // Inline function 'kotlin.text.uppercase' call
  // Inline function 'kotlin.js.asDynamic' call
  // Inline function 'kotlin.js.unsafeCast' call
  var uppercase = toString(_this__u8e3s4).toUpperCase();
  return uppercase.length > 1 ? _this__u8e3s4 : charCodeAt(uppercase, 0);
}
var Regex$Companion$instance;
function Regex$Companion$getInstance() {
  Regex$static_init();
  return Regex$Companion$instance;
}
var Regex$static_init_state;
function Regex$static_init() {
  var state = Regex$static_init_state;
  if (!state)
    return Unit$instance;
  if (state === 2) {
    staticInitializationFailureWithClassName(Regex);
  }
  Regex$static_init_state = 0;
  try {
    if (Regex$Companion$instance == null)
      new Regex$Companion();
  } catch ($p) {
    var reason = $p;
    Regex$static_init_state = 2;
    staticInitializationFailure(reason);
  }
}
function Regex$Regex_init_$Init$(pattern, $this) {
  Regex$static_init();
  Regex.call($this, pattern, emptySet());
  return $this;
}
function Regex$Regex_init_$Create$(pattern) {
  return Regex$Regex_init_$Init$(pattern, objectCreate(protoOf(Regex)));
}
function Regex$Companion() {
  Regex$Companion$instance = this;
  this.y6_1 = new RegExp('[\\\\^$*+?.()|[\\]{}]', 'g');
  this.z6_1 = new RegExp('[\\\\$]', 'g');
  this.a7_1 = new RegExp('\\$', 'g');
}
function Regex(pattern, options) {
  Regex$Companion$getInstance();
  Regex$static_init();
  this.b7_1 = pattern;
  this.c7_1 = toSet(options);
  this.d7_1 = new RegExp(pattern, toFlags(options, 'gu'));
  this.e7_1 = null;
  this.f7_1 = null;
}
protoOf(Regex).g7 = function (input) {
  reset(this.d7_1);
  var match = this.d7_1.exec(toString_1(input));
  return !(match == null) && match.index === 0 && this.d7_1.lastIndex === charSequenceLength(input);
};
protoOf(Regex).toString = function () {
  return this.d7_1.toString();
};
function toFlags(_this__u8e3s4, prepend) {
  return joinToString_0(_this__u8e3s4, '', prepend, VOID, VOID, VOID, toFlags$lambda);
}
function toFlags$lambda(it) {
  return it.j7_1;
}
var STRING_CASE_INSENSITIVE_ORDER;
function substring(_this__u8e3s4, startIndex) {
  _init_properties_stringJs_kt__bg7zye();
  // Inline function 'kotlin.js.asDynamic' call
  return _this__u8e3s4.substring(startIndex);
}
function substring_0(_this__u8e3s4, startIndex, endIndex) {
  _init_properties_stringJs_kt__bg7zye();
  // Inline function 'kotlin.js.asDynamic' call
  return _this__u8e3s4.substring(startIndex, endIndex);
}
function compareTo_0(_this__u8e3s4, other, ignoreCase) {
  ignoreCase = ignoreCase === VOID ? false : ignoreCase;
  _init_properties_stringJs_kt__bg7zye();
  if (ignoreCase) {
    var n1 = _this__u8e3s4.length;
    var n2 = other.length;
    // Inline function 'kotlin.comparisons.minOf' call
    var min = Math.min(n1, n2);
    if (min === 0)
      return n1 - n2 | 0;
    var inductionVariable = 0;
    if (inductionVariable < min)
      do {
        var index = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        var thisChar = charCodeAt(_this__u8e3s4, index);
        var otherChar = charCodeAt(other, index);
        if (!(thisChar === otherChar)) {
          thisChar = uppercaseChar(thisChar);
          otherChar = uppercaseChar(otherChar);
          if (!(thisChar === otherChar)) {
            // Inline function 'kotlin.text.lowercaseChar' call
            // Inline function 'kotlin.text.lowercase' call
            var this_0 = thisChar;
            // Inline function 'kotlin.js.asDynamic' call
            // Inline function 'kotlin.js.unsafeCast' call
            var tmp$ret$2 = toString(this_0).toLowerCase();
            thisChar = charCodeAt(tmp$ret$2, 0);
            // Inline function 'kotlin.text.lowercaseChar' call
            // Inline function 'kotlin.text.lowercase' call
            var this_1 = otherChar;
            // Inline function 'kotlin.js.asDynamic' call
            // Inline function 'kotlin.js.unsafeCast' call
            var tmp$ret$6 = toString(this_1).toLowerCase();
            otherChar = charCodeAt(tmp$ret$6, 0);
            if (!(thisChar === otherChar)) {
              return Char$compareTo_impl_dm7mnv(thisChar, otherChar);
            }
          }
        }
      }
       while (inductionVariable < min);
    return n1 - n2 | 0;
  } else {
    return compareTo(_this__u8e3s4, other);
  }
}
function sam$kotlin_Comparator$0(function_0) {
  this.k7_1 = function_0;
}
protoOf(sam$kotlin_Comparator$0).l7 = function (a, b) {
  return this.k7_1(a, b);
};
protoOf(sam$kotlin_Comparator$0).compare = function (a, b) {
  return this.l7(a, b);
};
protoOf(sam$kotlin_Comparator$0).v1 = function () {
  return this.k7_1;
};
protoOf(sam$kotlin_Comparator$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, Comparator)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$kotlin_Comparator$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function STRING_CASE_INSENSITIVE_ORDER$lambda(a, b) {
  _init_properties_stringJs_kt__bg7zye();
  return compareTo_0(a, b, true);
}
var properties_initialized_stringJs_kt_nta8o4;
function _init_properties_stringJs_kt__bg7zye() {
  var state = properties_initialized_stringJs_kt_nta8o4;
  if (!state)
    return Unit$instance;
  if (state === 2)
    staticInitializationFailureWithClassName();
  properties_initialized_stringJs_kt_nta8o4 = 0;
  try {
    var tmp = STRING_CASE_INSENSITIVE_ORDER$lambda;
    STRING_CASE_INSENSITIVE_ORDER = new sam$kotlin_Comparator$0(tmp);
  } catch ($p) {
    var reason = $p;
    properties_initialized_stringJs_kt_nta8o4 = 2;
    staticInitializationFailure(reason);
  }
}
function addSuppressed(_this__u8e3s4, exception) {
  if (!(_this__u8e3s4 === exception)) {
    // Inline function 'kotlin.js.asDynamic' call
    // Inline function 'kotlin.js.unsafeCast' call
    var suppressed = _this__u8e3s4._suppressed;
    if (suppressed == null) {
      // Inline function 'kotlin.js.asDynamic' call
      _this__u8e3s4._suppressed = mutableListOf([exception]);
    } else {
      suppressed.e(exception);
    }
  }
}
function AbstractCollection$AbstractCollection$toString$lambda(this$0) {
  return function (it) {
    return it === this$0 ? '(this Collection)' : toString_0(it);
  };
}
function AbstractCollection() {
}
protoOf(AbstractCollection).p = function (element) {
  var tmp$ret$0;
  $l$block_0: {
    // Inline function 'kotlin.collections.any' call
    var tmp;
    if (isInterface(this, Collection)) {
      tmp = this.k();
    } else {
      tmp = false;
    }
    if (tmp) {
      tmp$ret$0 = false;
      break $l$block_0;
    }
    var _iterator__ex2g4s = this.f();
    while (_iterator__ex2g4s.g()) {
      var element_0 = _iterator__ex2g4s.h();
      if (equals(element_0, element)) {
        tmp$ret$0 = true;
        break $l$block_0;
      }
    }
    tmp$ret$0 = false;
  }
  return tmp$ret$0;
};
protoOf(AbstractCollection).f1 = function (elements) {
  var tmp$ret$0;
  $l$block_0: {
    // Inline function 'kotlin.collections.all' call
    var tmp;
    if (isInterface(elements, Collection)) {
      tmp = elements.k();
    } else {
      tmp = false;
    }
    if (tmp) {
      tmp$ret$0 = true;
      break $l$block_0;
    }
    var _iterator__ex2g4s = elements.f();
    while (_iterator__ex2g4s.g()) {
      var element = _iterator__ex2g4s.h();
      if (!this.p(element)) {
        tmp$ret$0 = false;
        break $l$block_0;
      }
    }
    tmp$ret$0 = true;
  }
  return tmp$ret$0;
};
protoOf(AbstractCollection).k = function () {
  return this.i() === 0;
};
protoOf(AbstractCollection).toString = function () {
  return joinToString_0(this, ', ', '[', ']', VOID, VOID, AbstractCollection$AbstractCollection$toString$lambda(this));
};
protoOf(AbstractCollection).toArray = function () {
  return collectionToArray(this);
};
var AbstractList$SubList$static_init_state;
function AbstractList$SubList$static_init() {
  var state = AbstractList$SubList$static_init_state;
  if (!state)
    return Unit$instance;
  if (state === 2) {
    staticInitializationFailureWithClassName(AbstractList$SubList);
  }
  AbstractList$SubList$static_init_state = 0;
}
var AbstractList$Companion$instance;
function AbstractList$SubList(list, fromIndex, toIndex) {
  AbstractList$SubList$static_init();
  AbstractList.call(this);
  this.m7_1 = list;
  this.n7_1 = fromIndex;
  this.o7_1 = 0;
  AbstractList$Companion$instance.w2(this.n7_1, toIndex, this.m7_1.i());
  this.o7_1 = toIndex - this.n7_1 | 0;
}
protoOf(AbstractList$SubList).j = function (index) {
  AbstractList$Companion$instance.y2(index, this.o7_1);
  return this.m7_1.j(this.n7_1 + index | 0);
};
protoOf(AbstractList$SubList).i = function () {
  return this.o7_1;
};
protoOf(AbstractList$SubList).h1 = function (fromIndex, toIndex) {
  AbstractList$Companion$instance.w2(fromIndex, toIndex, this.o7_1);
  return new AbstractList$SubList(this.m7_1, this.n7_1 + fromIndex | 0, this.n7_1 + toIndex | 0);
};
function AbstractList$IteratorImpl($outer) {
  this.q7_1 = $outer;
  this.p7_1 = 0;
}
protoOf(AbstractList$IteratorImpl).g = function () {
  return this.p7_1 < this.q7_1.i();
};
protoOf(AbstractList$IteratorImpl).h = function () {
  if (!this.g())
    throw NoSuchElementException$NoSuchElementException_init_$Create$();
  var _unary__edvuaz = this.p7_1;
  this.p7_1 = _unary__edvuaz + 1 | 0;
  return this.q7_1.j(_unary__edvuaz);
};
function AbstractList$ListIteratorImpl($outer, index) {
  this.t7_1 = $outer;
  AbstractList$IteratorImpl.call(this, $outer);
  AbstractList$Companion$instance.p2(index, this.t7_1.i());
  this.p7_1 = index;
}
protoOf(AbstractList$ListIteratorImpl).q2 = function () {
  return this.p7_1 > 0;
};
protoOf(AbstractList$ListIteratorImpl).r2 = function () {
  if (!this.q2())
    throw NoSuchElementException$NoSuchElementException_init_$Create$();
  this.p7_1 = this.p7_1 - 1 | 0;
  return this.t7_1.j(this.p7_1);
};
function AbstractList$Companion() {
  this.o2_1 = 2147483639;
}
protoOf(AbstractList$Companion).y2 = function (index, size) {
  if (index < 0 || index >= size) {
    throw IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0('index: ' + index + ', size: ' + size);
  }
};
protoOf(AbstractList$Companion).p2 = function (index, size) {
  if (index < 0 || index > size) {
    throw IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0('index: ' + index + ', size: ' + size);
  }
};
protoOf(AbstractList$Companion).w2 = function (fromIndex, toIndex, size) {
  if (fromIndex < 0 || toIndex > size) {
    throw IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0('fromIndex: ' + fromIndex + ', toIndex: ' + toIndex + ', size: ' + size);
  }
  if (fromIndex > toIndex) {
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0('fromIndex: ' + fromIndex + ' > toIndex: ' + toIndex);
  }
};
protoOf(AbstractList$Companion).n5 = function (oldCapacity, minCapacity) {
  var newCapacity = oldCapacity + (oldCapacity >> 1) | 0;
  if ((newCapacity - minCapacity | 0) < 0)
    newCapacity = minCapacity;
  if ((newCapacity - 2147483639 | 0) > 0)
    newCapacity = minCapacity > 2147483639 ? 2147483647 : 2147483639;
  return newCapacity;
};
protoOf(AbstractList$Companion).b3 = function (c) {
  var hashCode = 1;
  var _iterator__ex2g4s = c.f();
  while (_iterator__ex2g4s.g()) {
    var e = _iterator__ex2g4s.h();
    var tmp1_elvis_lhs = e == null ? null : hashCode_0(e);
    hashCode = imul_0(31, hashCode) + (tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs) | 0;
  }
  return hashCode;
};
protoOf(AbstractList$Companion).a3 = function (c, other) {
  if (!(c.i() === other.i()))
    return false;
  var otherIterator = other.f();
  var _iterator__ex2g4s = c.f();
  while (_iterator__ex2g4s.g()) {
    var elem = _iterator__ex2g4s.h();
    var elemOther = otherIterator.h();
    if (!equals(elem, elemOther)) {
      return false;
    }
  }
  return true;
};
function AbstractList() {
  AbstractCollection.call(this);
}
protoOf(AbstractList).f = function () {
  return new AbstractList$IteratorImpl(this);
};
protoOf(AbstractList).q = function (element) {
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.collections.indexOfFirst' call
    var index = 0;
    var _iterator__ex2g4s = this.f();
    while (_iterator__ex2g4s.g()) {
      var item = _iterator__ex2g4s.h();
      if (equals(item, element)) {
        tmp$ret$0 = index;
        break $l$block;
      }
      index = index + 1 | 0;
    }
    tmp$ret$0 = -1;
  }
  return tmp$ret$0;
};
protoOf(AbstractList).g1 = function (index) {
  return new AbstractList$ListIteratorImpl(this, index);
};
protoOf(AbstractList).h1 = function (fromIndex, toIndex) {
  return new AbstractList$SubList(this, fromIndex, toIndex);
};
protoOf(AbstractList).equals = function (other) {
  if (other === this)
    return true;
  if (!(!(other == null) && isInterface(other, KtList)))
    return false;
  return AbstractList$Companion$instance.a3(this, other);
};
protoOf(AbstractList).hashCode = function () {
  return AbstractList$Companion$instance.b3(this);
};
var AbstractMap$Companion$instance;
function AbstractMap$toString($this, entry) {
  return AbstractMap$toString_0($this, entry.i1()) + '=' + AbstractMap$toString_0($this, entry.j1());
}
function AbstractMap$toString_0($this, o) {
  return o === $this ? '(this Map)' : toString_0(o);
}
function AbstractMap$implFindEntry($this, key) {
  var tmp0 = $this.n1();
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.collections.firstOrNull' call
    var _iterator__ex2g4s = tmp0.f();
    while (_iterator__ex2g4s.g()) {
      var element = _iterator__ex2g4s.h();
      if (equals(element.i1(), key)) {
        tmp$ret$0 = element;
        break $l$block;
      }
    }
    tmp$ret$0 = null;
  }
  return tmp$ret$0;
}
function AbstractMap$Companion() {
}
function AbstractMap$AbstractMap$toString$lambda(this$0) {
  return function (it) {
    return AbstractMap$toString(this$0, it);
  };
}
function AbstractMap() {
  this.m3_1 = null;
  this.n3_1 = null;
}
protoOf(AbstractMap).k1 = function (key) {
  return !(AbstractMap$implFindEntry(this, key) == null);
};
protoOf(AbstractMap).l1 = function (value) {
  var tmp0 = this.n1();
  var tmp$ret$0;
  $l$block_0: {
    // Inline function 'kotlin.collections.any' call
    var tmp;
    if (isInterface(tmp0, Collection)) {
      tmp = tmp0.k();
    } else {
      tmp = false;
    }
    if (tmp) {
      tmp$ret$0 = false;
      break $l$block_0;
    }
    var _iterator__ex2g4s = tmp0.f();
    while (_iterator__ex2g4s.g()) {
      var element = _iterator__ex2g4s.h();
      if (equals(element.j1(), value)) {
        tmp$ret$0 = true;
        break $l$block_0;
      }
    }
    tmp$ret$0 = false;
  }
  return tmp$ret$0;
};
protoOf(AbstractMap).o3 = function (entry) {
  if (!(!(entry == null) && isInterface(entry, Map$Entry)))
    return false;
  var key = entry.i1();
  var value = entry.j1();
  // Inline function 'kotlin.collections.get' call
  var ourValue = (isInterface(this, KtMap) ? this : THROW_CCE()).m1(key);
  if (!equals(value, ourValue)) {
    return false;
  }
  var tmp;
  if (ourValue == null) {
    // Inline function 'kotlin.collections.containsKey' call
    tmp = !(isInterface(this, KtMap) ? this : THROW_CCE()).k1(key);
  } else {
    tmp = false;
  }
  if (tmp) {
    return false;
  }
  return true;
};
protoOf(AbstractMap).equals = function (other) {
  if (other === this)
    return true;
  if (!(!(other == null) && isInterface(other, KtMap)))
    return false;
  if (!(this.i() === other.i()))
    return false;
  var tmp0 = other.n1();
  var tmp$ret$0;
  $l$block_0: {
    // Inline function 'kotlin.collections.all' call
    var tmp;
    if (isInterface(tmp0, Collection)) {
      tmp = tmp0.k();
    } else {
      tmp = false;
    }
    if (tmp) {
      tmp$ret$0 = true;
      break $l$block_0;
    }
    var _iterator__ex2g4s = tmp0.f();
    while (_iterator__ex2g4s.g()) {
      var element = _iterator__ex2g4s.h();
      if (!this.o3(element)) {
        tmp$ret$0 = false;
        break $l$block_0;
      }
    }
    tmp$ret$0 = true;
  }
  return tmp$ret$0;
};
protoOf(AbstractMap).m1 = function (key) {
  var tmp0_safe_receiver = AbstractMap$implFindEntry(this, key);
  return tmp0_safe_receiver == null ? null : tmp0_safe_receiver.j1();
};
protoOf(AbstractMap).hashCode = function () {
  return hashCode_0(this.n1());
};
protoOf(AbstractMap).k = function () {
  return this.i() === 0;
};
protoOf(AbstractMap).i = function () {
  return this.n1().i();
};
protoOf(AbstractMap).toString = function () {
  var tmp = this.n1();
  return joinToString_0(tmp, ', ', '{', '}', VOID, VOID, AbstractMap$AbstractMap$toString$lambda(this));
};
var AbstractSet$Companion$instance;
function AbstractSet$Companion() {
}
protoOf(AbstractSet$Companion).q3 = function (c) {
  var hashCode = 0;
  var _iterator__ex2g4s = c.f();
  while (_iterator__ex2g4s.g()) {
    var element = _iterator__ex2g4s.h();
    var tmp1_elvis_lhs = element == null ? null : hashCode_0(element);
    hashCode = hashCode + (tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs) | 0;
  }
  return hashCode;
};
protoOf(AbstractSet$Companion).p3 = function (c, other) {
  if (!(c.i() === other.i()))
    return false;
  return c.f1(other);
};
function get_lastIndex(_this__u8e3s4) {
  return _this__u8e3s4.i() - 1 | 0;
}
function throwIndexOverflow() {
  throw ArithmeticException$ArithmeticException_init_$Create$_0('Index overflow has happened.');
}
function collectionToArrayCommonImpl(collection) {
  if (collection.k()) {
    // Inline function 'kotlin.emptyArray' call
    return [];
  }
  // Inline function 'kotlin.arrayOfNulls' call
  var size = collection.i();
  var destination = Array(size);
  var iterator = collection.f();
  var index = 0;
  while (iterator.g()) {
    var _unary__edvuaz = index;
    index = _unary__edvuaz + 1 | 0;
    destination[_unary__edvuaz] = iterator.h();
  }
  return destination;
}
function get_indices(_this__u8e3s4) {
  return numberRangeToNumber(0, _this__u8e3s4.i() - 1 | 0);
}
function emptyList() {
  return EmptyList$getInstance();
}
function mutableListOf(elements) {
  var tmp;
  if (elements.length === 0) {
    tmp = ArrayList$ArrayList_init_$Create$();
  } else {
    // Inline function 'kotlin.collections.asArrayList' call
    // Inline function 'kotlin.js.unsafeCast' call
    // Inline function 'kotlin.js.asDynamic' call
    tmp = new ArrayList(elements);
  }
  return tmp;
}
function listOf_0(elements) {
  return elements.length > 0 ? asList(elements) : emptyList();
}
var EmptyList$instance;
function EmptyList$getInstance() {
  if (EmptyList$instance == null)
    new EmptyList();
  return EmptyList$instance;
}
function EmptyList() {
  EmptyList$instance = this;
  this.u7_1 = new Long(-1478467534, -1720727600);
}
protoOf(EmptyList).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, KtList)) {
    tmp = other.k();
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(EmptyList).hashCode = function () {
  return 1;
};
protoOf(EmptyList).toString = function () {
  return '[]';
};
protoOf(EmptyList).i = function () {
  return 0;
};
protoOf(EmptyList).k = function () {
  return true;
};
protoOf(EmptyList).v7 = function (element) {
  return false;
};
protoOf(EmptyList).p = function (element) {
  if (!false)
    return false;
  var tmp = ensureNotNull(element);
  var tmp_0;
  if (false) {
    tmp_0 = tmp;
  } else {
    tmp_0 = THROW_CCE();
  }
  return this.v7(tmp_0);
};
protoOf(EmptyList).j = function (index) {
  throw IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0("Empty list doesn't contain element at index " + index + '.');
};
protoOf(EmptyList).w7 = function (element) {
  return -1;
};
protoOf(EmptyList).q = function (element) {
  if (!false)
    return -1;
  var tmp = ensureNotNull(element);
  var tmp_0;
  if (false) {
    tmp_0 = tmp;
  } else {
    tmp_0 = THROW_CCE();
  }
  return this.w7(tmp_0);
};
protoOf(EmptyList).f = function () {
  return EmptyIterator$instance;
};
protoOf(EmptyList).g1 = function (index) {
  if (!(index === 0))
    throw IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0('Index: ' + index);
  return EmptyIterator$instance;
};
protoOf(EmptyList).h1 = function (fromIndex, toIndex) {
  if (fromIndex === 0 && toIndex === 0)
    return this;
  throw IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0('fromIndex: ' + fromIndex + ', toIndex: ' + toIndex);
};
var EmptyIterator$instance;
function EmptyIterator() {
}
protoOf(EmptyIterator).g = function () {
  return false;
};
protoOf(EmptyIterator).q2 = function () {
  return false;
};
protoOf(EmptyIterator).h = function () {
  throw NoSuchElementException$NoSuchElementException_init_$Create$();
};
protoOf(EmptyIterator).r2 = function () {
  throw NoSuchElementException$NoSuchElementException_init_$Create$();
};
function optimizeReadOnlyList(_this__u8e3s4) {
  switch (_this__u8e3s4.i()) {
    case 0:
      return emptyList();
    case 1:
      return listOf(_this__u8e3s4.j(0));
    default:
      return _this__u8e3s4;
  }
}
function collectionSizeOrDefault(_this__u8e3s4, default_0) {
  var tmp;
  if (isInterface(_this__u8e3s4, Collection)) {
    tmp = _this__u8e3s4.i();
  } else {
    tmp = default_0;
  }
  return tmp;
}
function getOrImplicitDefault(_this__u8e3s4, key) {
  if (isInterface(_this__u8e3s4, MapWithDefault))
    return _this__u8e3s4.x7(key);
  var tmp$ret$0;
  $l$block_0: {
    // Inline function 'kotlin.collections.getOrElseIfMissing' call
    var value = _this__u8e3s4.m1(key);
    if (value == null && !_this__u8e3s4.k1(key)) {
      throw NoSuchElementException$NoSuchElementException_init_$Create$_0('Key ' + toString_0(key) + ' is missing in the map.');
    } else {
      tmp$ret$0 = value;
      break $l$block_0;
    }
  }
  return tmp$ret$0;
}
function MapWithDefault() {
}
function getValue(_this__u8e3s4, key) {
  return getOrImplicitDefault(_this__u8e3s4, key);
}
function emptyMap() {
  var tmp = EmptyMap$getInstance();
  return isInterface(tmp, KtMap) ? tmp : THROW_CCE();
}
function toMap(_this__u8e3s4) {
  switch (_this__u8e3s4.i()) {
    case 0:
      var tmp = emptyMap();
      break;
    case 1:
      // Inline function 'kotlin.collections.toSingletonMap' call

      tmp = toMutableMap(_this__u8e3s4);
      break;
    default:
      tmp = toMutableMap(_this__u8e3s4);
      break;
  }
  return tmp;
}
var EmptyMap$instance;
function EmptyMap$getInstance() {
  if (EmptyMap$instance == null)
    new EmptyMap();
  return EmptyMap$instance;
}
function EmptyMap() {
  EmptyMap$instance = this;
  this.y7_1 = new Long(-888910638, 1920087921);
}
protoOf(EmptyMap).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, KtMap)) {
    tmp = other.k();
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(EmptyMap).hashCode = function () {
  return 0;
};
protoOf(EmptyMap).toString = function () {
  return '{}';
};
protoOf(EmptyMap).i = function () {
  return 0;
};
protoOf(EmptyMap).k = function () {
  return true;
};
protoOf(EmptyMap).z7 = function (key) {
  return false;
};
protoOf(EmptyMap).k1 = function (key) {
  if (!true)
    return false;
  return this.z7(key);
};
protoOf(EmptyMap).a8 = function (key) {
  return null;
};
protoOf(EmptyMap).m1 = function (key) {
  if (!true)
    return null;
  return this.a8(key);
};
protoOf(EmptyMap).n1 = function () {
  return EmptySet$getInstance();
};
function toMutableMap(_this__u8e3s4) {
  return LinkedHashMap$LinkedHashMap_init_$Create$_1(_this__u8e3s4);
}
function removeAll(_this__u8e3s4, predicate) {
  return filterInPlace(_this__u8e3s4, predicate, true);
}
function filterInPlace(_this__u8e3s4, predicate, predicateResultToRemove) {
  var result = false;
  // Inline function 'kotlin.with' call
  var $this$with = _this__u8e3s4.f();
  while ($this$with.g())
    if (predicate($this$with.h()) === predicateResultToRemove) {
      $this$with.d2();
      result = true;
    }
  return result;
}
function addAll(_this__u8e3s4, elements) {
  return _this__u8e3s4.o(asList(elements));
}
function IntIterator() {
}
protoOf(IntIterator).h = function () {
  return this.b8();
};
function asReversed(_this__u8e3s4) {
  return new ReversedListReadOnly(_this__u8e3s4);
}
var ReversedListReadOnly$static_init_state;
function ReversedListReadOnly$static_init() {
  var state = ReversedListReadOnly$static_init_state;
  if (!state)
    return Unit$instance;
  if (state === 2) {
    staticInitializationFailureWithClassName(ReversedListReadOnly);
  }
  ReversedListReadOnly$static_init_state = 0;
}
function ReversedListReadOnly$listIterator$1(this$0, $index) {
  this.d8_1 = this$0;
  this.c8_1 = this$0.e8_1.g1(reversePositionIndex(this$0, $index));
}
protoOf(ReversedListReadOnly$listIterator$1).g = function () {
  return this.c8_1.q2();
};
protoOf(ReversedListReadOnly$listIterator$1).q2 = function () {
  return this.c8_1.g();
};
protoOf(ReversedListReadOnly$listIterator$1).h = function () {
  return this.c8_1.r2();
};
protoOf(ReversedListReadOnly$listIterator$1).r2 = function () {
  return this.c8_1.h();
};
function ReversedListReadOnly(delegate) {
  ReversedListReadOnly$static_init();
  AbstractList.call(this);
  this.e8_1 = delegate;
}
protoOf(ReversedListReadOnly).i = function () {
  return this.e8_1.i();
};
protoOf(ReversedListReadOnly).j = function (index) {
  return this.e8_1.j(reverseElementIndex(this, index));
};
protoOf(ReversedListReadOnly).f = function () {
  return this.g1(0);
};
protoOf(ReversedListReadOnly).g1 = function (index) {
  return new ReversedListReadOnly$listIterator$1(this, index);
};
function reverseElementIndex(_this__u8e3s4, index) {
  var tmp;
  if (0 <= index ? index <= get_lastIndex(_this__u8e3s4) : false) {
    tmp = get_lastIndex(_this__u8e3s4) - index | 0;
  } else {
    throw IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0('Element index ' + index + ' must be in range [' + numberRangeToNumber(0, get_lastIndex(_this__u8e3s4)).toString() + '].');
  }
  return tmp;
}
function reversePositionIndex(_this__u8e3s4, index) {
  var tmp;
  if (0 <= index ? index <= _this__u8e3s4.i() : false) {
    tmp = _this__u8e3s4.i() - index | 0;
  } else {
    throw IndexOutOfBoundsException$IndexOutOfBoundsException_init_$Create$_0('Position index ' + index + ' must be in range [' + numberRangeToNumber(0, _this__u8e3s4.i()).toString() + '].');
  }
  return tmp;
}
function emptySet() {
  return EmptySet$getInstance();
}
var EmptySet$instance;
function EmptySet$getInstance() {
  if (EmptySet$instance == null)
    new EmptySet();
  return EmptySet$instance;
}
function EmptySet() {
  EmptySet$instance = this;
  this.f8_1 = new Long(1993859828, 793161749);
}
protoOf(EmptySet).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, KtSet)) {
    tmp = other.k();
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(EmptySet).hashCode = function () {
  return 0;
};
protoOf(EmptySet).toString = function () {
  return '[]';
};
protoOf(EmptySet).i = function () {
  return 0;
};
protoOf(EmptySet).k = function () {
  return true;
};
protoOf(EmptySet).v7 = function (element) {
  return false;
};
protoOf(EmptySet).p = function (element) {
  if (!false)
    return false;
  var tmp = ensureNotNull(element);
  var tmp_0;
  if (false) {
    tmp_0 = tmp;
  } else {
    tmp_0 = THROW_CCE();
  }
  return this.v7(tmp_0);
};
protoOf(EmptySet).g8 = function (elements) {
  return elements.k();
};
protoOf(EmptySet).f1 = function (elements) {
  return this.g8(elements);
};
protoOf(EmptySet).f = function () {
  return EmptyIterator$instance;
};
function optimizeReadOnlySet(_this__u8e3s4) {
  switch (_this__u8e3s4.i()) {
    case 0:
      return emptySet();
    case 1:
      return setOf(_this__u8e3s4.f().h());
    default:
      return _this__u8e3s4;
  }
}
function hashSetOf(elements) {
  return toCollection(elements, HashSet$HashSet_init_$Create$_0(mapCapacity(elements.length)));
}
function getProgressionLastElement(start, end, step) {
  var tmp;
  if (step > 0) {
    tmp = start >= end ? end : end - differenceModulo(end, start, step) | 0;
  } else if (step < 0) {
    tmp = start <= end ? end : end + differenceModulo(start, end, -step | 0) | 0;
  } else {
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0('Step is zero.');
  }
  return tmp;
}
function differenceModulo(a, b, c) {
  return mod(mod(a, c) - mod(b, c) | 0, c);
}
function mod(a, b) {
  var mod = a % b | 0;
  return mod >= 0 ? mod : mod + b | 0;
}
var IntRange$Companion$instance;
function IntRange$Companion$getInstance() {
  IntRange$static_init();
  return IntRange$Companion$instance;
}
var IntRange$static_init_state;
function IntRange$static_init() {
  var state = IntRange$static_init_state;
  if (!state)
    return Unit$instance;
  if (state === 2) {
    staticInitializationFailureWithClassName(IntRange);
  }
  IntRange$static_init_state = 0;
  try {
    if (IntRange$Companion$instance == null)
      new IntRange$Companion();
  } catch ($p) {
    var reason = $p;
    IntRange$static_init_state = 2;
    staticInitializationFailure(reason);
  }
}
function IntRange$Companion() {
  IntRange$Companion$instance = this;
  this.r_1 = new IntRange(1, 0);
}
function IntRange(start, endInclusive) {
  IntRange$Companion$getInstance();
  IntRange$static_init();
  IntProgression.call(this, start, endInclusive, 1);
}
protoOf(IntRange).k = function () {
  return this.k8_1 > this.l8_1;
};
protoOf(IntRange).equals = function (other) {
  return protoOf(IntProgression).equals.call(this, other);
};
protoOf(IntRange).hashCode = function () {
  return protoOf(IntProgression).hashCode.call(this);
};
protoOf(IntRange).toString = function () {
  return '' + this.k8_1 + '..' + this.l8_1;
};
function IntProgressionIterator(first, last, step) {
  IntIterator.call(this);
  this.n8_1 = step;
  this.o8_1 = last;
  this.p8_1 = this.n8_1 > 0 ? first <= last : first >= last;
  this.q8_1 = this.p8_1 ? first : this.o8_1;
}
protoOf(IntProgressionIterator).g = function () {
  return this.p8_1;
};
protoOf(IntProgressionIterator).b8 = function () {
  var value = this.q8_1;
  if (value === this.o8_1) {
    if (!this.p8_1)
      throw NoSuchElementException$NoSuchElementException_init_$Create$();
    this.p8_1 = false;
  } else {
    this.q8_1 = this.q8_1 + this.n8_1 | 0;
  }
  return value;
};
var IntProgression$Companion$instance;
function IntProgression$Companion() {
}
function IntProgression(start, endInclusive, step) {
  if (step === 0)
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0('Step must be non-zero.');
  if (step === -2147483648)
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0('Step must be greater than Int.MIN_VALUE to avoid overflow on negation.');
  this.k8_1 = start;
  this.l8_1 = getProgressionLastElement(start, endInclusive, step);
  this.m8_1 = step;
}
protoOf(IntProgression).f = function () {
  return new IntProgressionIterator(this.k8_1, this.l8_1, this.m8_1);
};
protoOf(IntProgression).k = function () {
  return this.m8_1 > 0 ? this.k8_1 > this.l8_1 : this.k8_1 < this.l8_1;
};
protoOf(IntProgression).equals = function (other) {
  var tmp;
  if (other instanceof IntProgression) {
    tmp = this.k() && other.k() || (this.k8_1 === other.k8_1 && this.l8_1 === other.l8_1 && this.m8_1 === other.m8_1);
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(IntProgression).hashCode = function () {
  return this.k() ? -1 : imul_0(31, imul_0(31, this.k8_1) + this.l8_1 | 0) + this.m8_1 | 0;
};
protoOf(IntProgression).toString = function () {
  return this.m8_1 > 0 ? '' + this.k8_1 + '..' + this.l8_1 + ' step ' + this.m8_1 : '' + this.k8_1 + ' downTo ' + this.l8_1 + ' step ' + (-this.m8_1 | 0);
};
function appendElement(_this__u8e3s4, element, transform) {
  if (!(transform == null))
    _this__u8e3s4.d(transform(element));
  else {
    if (element == null || isCharSequence(element))
      _this__u8e3s4.d(element);
    else {
      if (element instanceof Char)
        _this__u8e3s4.p6(element.s_1);
      else {
        _this__u8e3s4.d(toString_1(element));
      }
    }
  }
}
function UnsafeLazyImpl(initializer) {
  this.r8_1 = initializer;
  this.s8_1 = UNINITIALIZED_VALUE$instance;
}
protoOf(UnsafeLazyImpl).j1 = function () {
  if (this.s8_1 === UNINITIALIZED_VALUE$instance) {
    this.s8_1 = ensureNotNull(this.r8_1)();
    this.r8_1 = null;
  }
  return this.s8_1;
};
protoOf(UnsafeLazyImpl).t8 = function () {
  return !(this.s8_1 === UNINITIALIZED_VALUE$instance);
};
protoOf(UnsafeLazyImpl).toString = function () {
  return this.t8() ? toString_0(this.j1()) : 'Lazy value not initialized yet.';
};
var UNINITIALIZED_VALUE$instance;
function UNINITIALIZED_VALUE() {
}
function Pair(first, second) {
  this.u8_1 = first;
  this.v8_1 = second;
}
protoOf(Pair).toString = function () {
  return '(' + toString_0(this.u8_1) + ', ' + toString_0(this.v8_1) + ')';
};
protoOf(Pair).w8 = function () {
  return this.u8_1;
};
protoOf(Pair).x8 = function () {
  return this.v8_1;
};
protoOf(Pair).hashCode = function () {
  var result = this.u8_1 == null ? 0 : hashCode_0(this.u8_1);
  result = imul_0(result, 31) + (this.v8_1 == null ? 0 : hashCode_0(this.v8_1)) | 0;
  return result;
};
protoOf(Pair).equals = function (other) {
  if (this === other)
    return true;
  if (!(other instanceof Pair))
    return false;
  if (!equals(this.u8_1, other.u8_1))
    return false;
  if (!equals(this.v8_1, other.v8_1))
    return false;
  return true;
};
function to(_this__u8e3s4, that) {
  return new Pair(_this__u8e3s4, that);
}
var UInt$Companion$instance;
function UInt$Companion$getInstance() {
  UInt$static_init();
  return UInt$Companion$instance;
}
var UInt$static_init_state;
function UInt$static_init() {
  var state = UInt$static_init_state;
  if (!state)
    return Unit$instance;
  if (state === 2) {
    staticInitializationFailureWithClassName(UInt);
  }
  UInt$static_init_state = 0;
  try {
    if (UInt$Companion$instance == null)
      new UInt$Companion();
  } catch ($p) {
    var reason = $p;
    UInt$static_init_state = 2;
    staticInitializationFailure(reason);
  }
}
function UInt$__init__impl__unqkj9(data) {
  UInt$static_init();
  return data;
}
function UInt$__get_data__impl__yvdep0($this) {
  return $this;
}
function UInt$Companion() {
  UInt$Companion$instance = this;
  this.y8_1 = UInt$__init__impl__unqkj9(0);
  this.z8_1 = UInt$__init__impl__unqkj9(-1);
  this.a9_1 = 4;
  this.b9_1 = 32;
}
function UInt$compareTo_impl_krl889($this, other) {
  return uintCompare(UInt$__get_data__impl__yvdep0($this), UInt$__get_data__impl__yvdep0(other));
}
function UInt$compareTo_impl_krl889_0($this, other) {
  var tmp = ensureNotNull(other);
  return UInt$compareTo_impl_krl889($this.c9_1, tmp instanceof UInt ? tmp.c9_1 : THROW_CCE());
}
function UInt$toString_impl_7thbfb($this) {
  // Inline function 'kotlin.uintToString' call
  // Inline function 'kotlin.uintToDouble' call
  return (UInt$__get_data__impl__yvdep0($this) >>> 0).toString();
}
function UInt$hashCode_impl_dxoldk($this) {
  return $this;
}
function UInt$equals_impl_y5a6zg($this, other) {
  if (!(other instanceof UInt))
    return false;
  if (!($this === other.c9_1))
    return false;
  return true;
}
function UInt(data) {
  UInt$Companion$getInstance();
  this.c9_1 = data;
}
protoOf(UInt).d9 = function (other) {
  return UInt$compareTo_impl_krl889(this.c9_1, other);
};
protoOf(UInt).e1 = function (other) {
  return UInt$compareTo_impl_krl889_0(this, other);
};
protoOf(UInt).toString = function () {
  return UInt$toString_impl_7thbfb(this.c9_1);
};
protoOf(UInt).hashCode = function () {
  return UInt$hashCode_impl_dxoldk(this.c9_1);
};
protoOf(UInt).equals = function (other) {
  return UInt$equals_impl_y5a6zg(this.c9_1, other);
};
function get_emptyFields() {
  _init_properties_RichStyle_kt__v3k2m5();
  return emptyFields;
}
var emptyFields;
function RichStyle$RichStyle_init_$Init$($this) {
  RichStyle.call($this, get_emptyFields());
  return $this;
}
function empty() {
  return RichStyle$RichStyle_init_$Init$(objectCreate(protoOf(RichStyle)));
}
function RichStyle(fields) {
  this.e9_1 = fields;
}
protoOf(RichStyle).f9 = function () {
  return this.e9_1.g9_1;
};
protoOf(RichStyle).o9 = function () {
  return this.e9_1.h9_1;
};
protoOf(RichStyle).p9 = function () {
  return this.e9_1.i9_1;
};
protoOf(RichStyle).q9 = function () {
  return this.e9_1.j9_1;
};
protoOf(RichStyle).r9 = function () {
  return this.e9_1.k9_1;
};
protoOf(RichStyle).s9 = function () {
  return this.e9_1.l9_1;
};
protoOf(RichStyle).t9 = function () {
  return this.e9_1.m9_1;
};
protoOf(RichStyle).u9 = function () {
  return this.e9_1.n9_1;
};
protoOf(RichStyle).withColor = function (value) {
  return new RichStyle(this.e9_1.v9(value));
};
protoOf(RichStyle).withFont = function (value) {
  return new RichStyle(this.e9_1.v9(VOID, value));
};
protoOf(RichStyle).withBold = function (value) {
  return new RichStyle(this.e9_1.v9(VOID, VOID, value));
};
protoOf(RichStyle).withItalic = function (value) {
  return new RichStyle(this.e9_1.v9(VOID, VOID, VOID, value));
};
protoOf(RichStyle).withUnderlined = function (value) {
  return new RichStyle(this.e9_1.v9(VOID, VOID, VOID, VOID, value));
};
protoOf(RichStyle).withStrikethrough = function (value) {
  return new RichStyle(this.e9_1.v9(VOID, VOID, VOID, VOID, VOID, value));
};
protoOf(RichStyle).withObfuscated = function (value) {
  return new RichStyle(this.e9_1.v9(VOID, VOID, VOID, VOID, VOID, VOID, value));
};
protoOf(RichStyle).withShadow = function (value) {
  return new RichStyle(this.e9_1.v9(VOID, VOID, VOID, VOID, VOID, VOID, VOID, value));
};
protoOf(RichStyle).w9 = function (parent) {
  var tmp;
  if (parent.e9_1 === get_emptyFields()) {
    tmp = this;
  } else if (this.e9_1 === get_emptyFields()) {
    tmp = parent;
  } else {
    var tmp0_elvis_lhs = this.color;
    var tmp_0 = tmp0_elvis_lhs == null ? parent.color : tmp0_elvis_lhs;
    var tmp1_elvis_lhs = this.font;
    var tmp_1 = tmp1_elvis_lhs == null ? parent.font : tmp1_elvis_lhs;
    var tmp2_elvis_lhs = this.bold;
    var tmp_2 = tmp2_elvis_lhs == null ? parent.bold : tmp2_elvis_lhs;
    var tmp3_elvis_lhs = this.italic;
    var tmp_3 = tmp3_elvis_lhs == null ? parent.italic : tmp3_elvis_lhs;
    var tmp4_elvis_lhs = this.underlined;
    var tmp_4 = tmp4_elvis_lhs == null ? parent.underlined : tmp4_elvis_lhs;
    var tmp5_elvis_lhs = this.strikethrough;
    var tmp_5 = tmp5_elvis_lhs == null ? parent.strikethrough : tmp5_elvis_lhs;
    var tmp6_elvis_lhs = this.obfuscated;
    var tmp_6 = tmp6_elvis_lhs == null ? parent.obfuscated : tmp6_elvis_lhs;
    var tmp7_elvis_lhs = this.shadow;
    tmp = new RichStyle(new Fields(tmp_0, tmp_1, tmp_2, tmp_3, tmp_4, tmp_5, tmp_6, tmp7_elvis_lhs == null ? parent.shadow : tmp7_elvis_lhs));
  }
  return tmp;
};
protoOf(RichStyle).equals = function (other) {
  var tmp;
  if (other instanceof RichStyle) {
    tmp = this.e9_1.equals(other.e9_1);
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(RichStyle).hashCode = function () {
  return this.e9_1.hashCode();
};
function Fields(color, font, bold, italic, underlined, strikethrough, obfuscated, shadow) {
  color = color === VOID ? null : color;
  font = font === VOID ? null : font;
  bold = bold === VOID ? null : bold;
  italic = italic === VOID ? null : italic;
  underlined = underlined === VOID ? null : underlined;
  strikethrough = strikethrough === VOID ? null : strikethrough;
  obfuscated = obfuscated === VOID ? null : obfuscated;
  shadow = shadow === VOID ? null : shadow;
  this.g9_1 = color;
  this.h9_1 = font;
  this.i9_1 = bold;
  this.j9_1 = italic;
  this.k9_1 = underlined;
  this.l9_1 = strikethrough;
  this.m9_1 = obfuscated;
  this.n9_1 = shadow;
}
protoOf(Fields).x9 = function (color, font, bold, italic, underlined, strikethrough, obfuscated, shadow) {
  return new Fields(color, font, bold, italic, underlined, strikethrough, obfuscated, shadow);
};
protoOf(Fields).v9 = function (color, font, bold, italic, underlined, strikethrough, obfuscated, shadow, $super) {
  color = color === VOID ? this.g9_1 : color;
  font = font === VOID ? this.h9_1 : font;
  bold = bold === VOID ? this.i9_1 : bold;
  italic = italic === VOID ? this.j9_1 : italic;
  underlined = underlined === VOID ? this.k9_1 : underlined;
  strikethrough = strikethrough === VOID ? this.l9_1 : strikethrough;
  obfuscated = obfuscated === VOID ? this.m9_1 : obfuscated;
  shadow = shadow === VOID ? this.n9_1 : shadow;
  return $super === VOID ? this.x9(color, font, bold, italic, underlined, strikethrough, obfuscated, shadow) : $super.x9.call(this, color, font, bold, italic, underlined, strikethrough, obfuscated, shadow);
};
protoOf(Fields).toString = function () {
  return 'Fields(' + 'color=' + this.g9_1 + ', ' + 'font=' + this.h9_1 + ', ' + 'bold=' + this.i9_1 + ', ' + 'italic=' + this.j9_1 + ', ' + 'underlined=' + this.k9_1 + ', ' + 'strikethrough=' + this.l9_1 + ', ' + 'obfuscated=' + this.m9_1 + ', ' + 'shadow=' + this.n9_1 + ')';
};
protoOf(Fields).hashCode = function () {
  var result = this.g9_1 == null ? 0 : getStringHashCode(this.g9_1);
  result = imul_0(result, 31) + (this.h9_1 == null ? 0 : getStringHashCode(this.h9_1)) | 0;
  result = imul_0(result, 31) + (this.i9_1 == null ? 0 : getBooleanHashCode(this.i9_1)) | 0;
  result = imul_0(result, 31) + (this.j9_1 == null ? 0 : getBooleanHashCode(this.j9_1)) | 0;
  result = imul_0(result, 31) + (this.k9_1 == null ? 0 : getBooleanHashCode(this.k9_1)) | 0;
  result = imul_0(result, 31) + (this.l9_1 == null ? 0 : getBooleanHashCode(this.l9_1)) | 0;
  result = imul_0(result, 31) + (this.m9_1 == null ? 0 : getBooleanHashCode(this.m9_1)) | 0;
  result = imul_0(result, 31) + (this.n9_1 == null ? 0 : this.n9_1) | 0;
  return result;
};
protoOf(Fields).equals = function (other) {
  if (this === other)
    return true;
  if (!(other instanceof Fields))
    return false;
  if (!(this.g9_1 == other.g9_1))
    return false;
  if (!(this.h9_1 == other.h9_1))
    return false;
  if (!(this.i9_1 == other.i9_1))
    return false;
  if (!(this.j9_1 == other.j9_1))
    return false;
  if (!(this.k9_1 == other.k9_1))
    return false;
  if (!(this.l9_1 == other.l9_1))
    return false;
  if (!(this.m9_1 == other.m9_1))
    return false;
  if (!(this.n9_1 == other.n9_1))
    return false;
  return true;
};
var properties_initialized_RichStyle_kt_auy6m3;
function _init_properties_RichStyle_kt__v3k2m5() {
  var state = properties_initialized_RichStyle_kt_auy6m3;
  if (!state)
    return Unit$instance;
  if (state === 2)
    staticInitializationFailureWithClassName();
  properties_initialized_RichStyle_kt_auy6m3 = 0;
  try {
    emptyFields = new Fields();
  } catch ($p) {
    var reason = $p;
    properties_initialized_RichStyle_kt_auy6m3 = 2;
    staticInitializationFailure(reason);
  }
}
function InlineElement() {
}
function RichText$runs$visit($this_buildList, span, parent) {
  var current = span.style.w9(parent);
  var tmp;
  // Inline function 'kotlin.text.isNotEmpty' call
  var this_0 = span.text;
  if (charSequenceLength(this_0) > 0) {
    tmp = true;
  } else {
    tmp = !(span.element == null);
  }
  if (tmp) {
    if (span.z9_1.k() && span.style === current) {
      $this_buildList.e(span);
    } else {
      $this_buildList.e(new RichText(span.text, current, VOID, span.element));
    }
  }
  var _iterator__ex2g4s = span.z9_1.f();
  while (_iterator__ex2g4s.g()) {
    var child = _iterator__ex2g4s.h();
    RichText$runs$visit($this_buildList, child, current);
  }
}
function RichText$plainText$appendSpan($this_buildString, span) {
  var tmp0_safe_receiver = span.element;
  var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : tmp0_safe_receiver.fallback;
  $this_buildString.o6(tmp1_elvis_lhs == null ? span.text : tmp1_elvis_lhs);
  var _iterator__ex2g4s = span.z9_1.f();
  while (_iterator__ex2g4s.g()) {
    var child = _iterator__ex2g4s.h();
    RichText$plainText$appendSpan($this_buildString, child);
  }
}
function RichText$styleGraphemes$restyle($transform, $index, run) {
  return new RichText(run.text, $transform.aa($index, run.style), VOID, run.element);
}
function RichText(text, style, children, element) {
  text = text === VOID ? '' : text;
  style = style === VOID ? empty() : style;
  children = children === VOID ? emptyList() : children;
  element = element === VOID ? null : element;
  this.text = text;
  this.style = style;
  this.element = element;
  var tmp;
  if (children.k()) {
    tmp = emptyList();
  } else {
    // Inline function 'kotlin.collections.buildList' call
    // Inline function 'kotlin.collections.buildListInternal' call
    // Inline function 'kotlin.apply' call
    var this_0 = ArrayList$ArrayList_init_$Create$();
    this_0.o(children);
    tmp = this_0.s3();
  }
  this.z9_1 = tmp;
  var tmp_0;
  if (this.element == null) {
    tmp_0 = true;
  } else {
    // Inline function 'kotlin.text.isEmpty' call
    var this_1 = this.text;
    tmp_0 = charSequenceLength(this_1) === 0;
  }
  // Inline function 'kotlin.require' call
  if (!tmp_0) {
    var message = 'An inline element occupies its own span.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
}
protoOf(RichText).ba = function () {
  return this.text;
};
protoOf(RichText).ca = function () {
  return this.style;
};
protoOf(RichText).da = function () {
  return this.element;
};
protoOf(RichText).ea = function () {
  return this.z9_1;
};
protoOf(RichText).fa = function () {
  // Inline function 'kotlin.collections.buildList' call
  // Inline function 'kotlin.collections.buildListInternal' call
  // Inline function 'kotlin.apply' call
  var this_0 = ArrayList$ArrayList_init_$Create$();
  RichText$runs$visit(this_0, this, empty());
  return this_0.s3();
};
protoOf(RichText).plainText = function () {
  // Inline function 'kotlin.text.buildString' call
  // Inline function 'kotlin.apply' call
  var this_0 = StringBuilder$StringBuilder_init_$Create$_0();
  RichText$plainText$appendSpan(this_0, this);
  return this_0.toString();
};
protoOf(RichText).ga = function () {
  return segment(this.fa());
};
protoOf(RichText).ha = function (transform) {
  // Inline function 'kotlin.collections.mapIndexed' call
  var this_0 = this.ga();
  // Inline function 'kotlin.collections.mapIndexedTo' call
  var destination = ArrayList$ArrayList_init_$Create$_0(collectionSizeOrDefault(this_0, 10));
  var index = 0;
  var _iterator__ex2g4s = this_0.f();
  while (_iterator__ex2g4s.g()) {
    var item = _iterator__ex2g4s.h();
    var _unary__edvuaz = index;
    index = _unary__edvuaz + 1 | 0;
    var index_0 = checkIndexOverflow(_unary__edvuaz);
    var tmp;
    if (item.z9_1.k()) {
      tmp = RichText$styleGraphemes$restyle(transform, index_0, item);
    } else {
      // Inline function 'kotlin.collections.map' call
      var this_1 = item.z9_1;
      // Inline function 'kotlin.collections.mapTo' call
      var destination_0 = ArrayList$ArrayList_init_$Create$_0(collectionSizeOrDefault(this_1, 10));
      var _iterator__ex2g4s_0 = this_1.f();
      while (_iterator__ex2g4s_0.g()) {
        var item_0 = _iterator__ex2g4s_0.h();
        var tmp$ret$5 = RichText$styleGraphemes$restyle(transform, index_0, item_0);
        destination_0.e(tmp$ret$5);
      }
      tmp = new RichText(VOID, VOID, destination_0);
    }
    var tmp$ret$2 = tmp;
    destination.e(tmp$ret$2);
  }
  var styled = destination;
  return new RichText(VOID, VOID, styled);
};
protoOf(RichText).truncate = function (count) {
  // Inline function 'kotlin.require' call
  if (!(count >= 0)) {
    var message = 'A grapheme count cannot be negative.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  if (count === 0)
    return new RichText();
  var units = this.ga();
  return count >= units.i() ? this : new RichText(VOID, VOID, units.h1(0, count));
};
protoOf(RichText).equals = function (other) {
  if (this === other)
    return true;
  var tmp;
  var tmp_0;
  var tmp_1;
  var tmp_2;
  if (other instanceof RichText) {
    tmp_2 = this.text === other.text;
  } else {
    tmp_2 = false;
  }
  if (tmp_2) {
    tmp_1 = this.style.equals(other.style);
  } else {
    tmp_1 = false;
  }
  if (tmp_1) {
    tmp_0 = equals(this.element, other.element);
  } else {
    tmp_0 = false;
  }
  if (tmp_0) {
    tmp = equals(this.z9_1, other.z9_1);
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(RichText).hashCode = function () {
  var tmp = imul_0(imul_0(getStringHashCode(this.text), 31) + this.style.hashCode() | 0, 31);
  // Inline function 'kotlin.hashCode' call
  var tmp0_safe_receiver = this.element;
  var tmp1_elvis_lhs = tmp0_safe_receiver == null ? null : hashCode_0(tmp0_safe_receiver);
  var tmp$ret$0 = tmp1_elvis_lhs == null ? 0 : tmp1_elvis_lhs;
  return imul_0(tmp + tmp$ret$0 | 0, 31) + hashCode_0(this.z9_1) | 0;
};
function richText(text, style, children, element) {
  text = text === VOID ? '' : text;
  style = style === VOID ? empty() : style;
  var tmp;
  if (children === VOID) {
    // Inline function 'kotlin.emptyArray' call
    tmp = [];
  } else {
    tmp = children;
  }
  children = tmp;
  element = element === VOID ? null : element;
  return new RichText(text, style, asList(children), element);
}
function GraphemeStyle() {
}
function segment(_this__u8e3s4) {
  // Inline function 'kotlin.collections.buildList' call
  // Inline function 'kotlin.collections.buildListInternal' call
  // Inline function 'kotlin.apply' call
  var this_0 = ArrayList$ArrayList_init_$Create$();
  var start = 0;
  var iterator = _this__u8e3s4.f();
  var index = 0;
  $l$loop: while (iterator.g()) {
    var index_0 = index;
    index = index + 1 | 0;
    var span = iterator.h();
    if (span.element == null)
      continue $l$loop;
    if (index_0 > start) {
      addText(this_0, _this__u8e3s4.h1(start, index_0));
    }
    this_0.e(span);
    start = index_0 + 1 | 0;
  }
  if (start < _this__u8e3s4.i()) {
    addText(this_0, _this__u8e3s4.h1(start, _this__u8e3s4.i()));
  }
  return this_0.s3();
}
function addText(_this__u8e3s4, spans) {
  var text = joinToString_0(spans, '', VOID, VOID, VOID, VOID, addText$lambda);
  var index = {_v: 0};
  var runEnd = {_v: first(spans).text.length};
  var offset = {_v: 0};
  var _iterator__ex2g4s = graphemeEnds(text).f();
  while (_iterator__ex2g4s.g()) {
    var end = _iterator__ex2g4s.h();
    var first_0 = addText$part(offset, runEnd, spans, index, text, end);
    if (offset._v === end) {
      _this__u8e3s4.e(first_0);
    } else {
      var parts = mutableListOf([first_0]);
      while (offset._v < end) {
        parts.e(addText$part(offset, runEnd, spans, index, text, end));
      }
      _this__u8e3s4.e(new RichText(VOID, VOID, parts));
    }
  }
}
function addText$lambda(it) {
  return it.text;
}
function addText$part(offset, runEnd, $spans, index, text, end) {
  if (offset._v === runEnd._v) {
    var tmp = runEnd._v;
    index._v = index._v + 1 | 0;
    runEnd._v = tmp + $spans.j(index._v).text.length | 0;
  }
  // Inline function 'kotlin.comparisons.minOf' call
  var a = runEnd._v;
  var limit = Math.min(a, end);
  var piece = new RichText(substring_0(text, offset._v, limit), $spans.j(index._v).style);
  offset._v = limit;
  return piece;
}
function get_graphemes() {
  _init_properties_Graphemes_kt__rvx0su();
  return graphemes;
}
var graphemes;
function graphemeEnds(text) {
  _init_properties_Graphemes_kt__rvx0su();
  // Inline function 'kotlin.collections.buildList' call
  // Inline function 'kotlin.collections.buildListInternal' call
  // Inline function 'kotlin.apply' call
  var this_0 = ArrayList$ArrayList_init_$Create$();
  var segments = get_graphemes().segment(text)[Symbol.iterator]();
  $l$loop: while (true) {
    var next = segments.next();
    var tmp = ensureNotNull(next.done);
    if (typeof tmp === 'boolean' ? tmp : THROW_CCE())
      break $l$loop;
    var tmp_0 = ensureNotNull(next.value.index);
    var tmp_1 = typeof tmp_0 === 'number' ? tmp_0 : THROW_CCE();
    var tmp_2 = ensureNotNull(next.value.segment);
    this_0.e(tmp_1 + (typeof tmp_2 === 'string' ? tmp_2 : THROW_CCE()).length | 0);
  }
  return this_0.s3();
}
var properties_initialized_Graphemes_kt_8o6xbg;
function _init_properties_Graphemes_kt__rvx0su() {
  var state = properties_initialized_Graphemes_kt_8o6xbg;
  if (!state)
    return Unit$instance;
  if (state === 2)
    staticInitializationFailureWithClassName();
  properties_initialized_Graphemes_kt_8o6xbg = 0;
  try {
    graphemes = new Intl.Segmenter(undefined, {granularity: 'grapheme'});
  } catch ($p) {
    var reason = $p;
    properties_initialized_Graphemes_kt_8o6xbg = 2;
    staticInitializationFailure(reason);
  }
}
function InlineIcon(value, fallback) {
  fallback = fallback === VOID ? null : fallback;
  this.value = value;
  this.ia_1 = fallback;
}
protoOf(InlineIcon).j1 = function () {
  return this.value;
};
protoOf(InlineIcon).y9 = function () {
  return this.ia_1;
};
function runs(content) {
  // Inline function 'kotlin.collections.toTypedArray' call
  var this_0 = content.fa();
  return copyToArray(this_0);
}
function graphemes_0(content) {
  // Inline function 'kotlin.collections.toTypedArray' call
  var this_0 = content.ga();
  return copyToArray(this_0);
}
function styleGraphemes(content, transform) {
  return content.ha(new sam$dev_tarkan_titlemanager_engine_text_GraphemeStyle$0(transform));
}
function sam$dev_tarkan_titlemanager_engine_text_GraphemeStyle$0(function_0) {
  this.ja_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_text_GraphemeStyle$0).aa = function (index, style) {
  return this.ja_1(index, style);
};
protoOf(sam$dev_tarkan_titlemanager_engine_text_GraphemeStyle$0).v1 = function () {
  return this.ja_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_text_GraphemeStyle$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, GraphemeStyle)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_text_GraphemeStyle$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function Placeholder$Placeholder$orElse$lambda(this$0, $fallback) {
  return function (it) {
    var tmp0_elvis_lhs = this$0.la_1(it);
    return tmp0_elvis_lhs == null ? $fallback : tmp0_elvis_lhs;
  };
}
function Placeholder$Placeholder$map$lambda(this$0, $transform) {
  return function (raw) {
    var tmp0_safe_receiver = this$0.la_1(raw);
    var tmp;
    if (tmp0_safe_receiver == null) {
      tmp = null;
    } else {
      // Inline function 'kotlin.let' call
      tmp = $transform.ma(tmp0_safe_receiver);
    }
    return tmp;
  };
}
function Placeholder(request, transform) {
  this.ka_1 = request;
  this.la_1 = transform;
}
protoOf(Placeholder).na = function () {
  return this.ka_1;
};
protoOf(Placeholder).oa = function () {
  return this.la_1;
};
protoOf(Placeholder).orElse = function (fallback) {
  return new Placeholder(this.ka_1, Placeholder$Placeholder$orElse$lambda(this, fallback));
};
protoOf(Placeholder).pa = function (transform) {
  return new Placeholder(this.ka_1, Placeholder$Placeholder$map$lambda(this, transform));
};
function placeholder(name, argument) {
  argument = argument === VOID ? null : argument;
  var tmp = new Request(name, argument);
  return new Placeholder(tmp, placeholder$lambda);
}
function constant(value) {
  return new Placeholder(null, constant$lambda(value));
}
function Request(name, argument) {
  this.name = name;
  this.argument = argument;
}
protoOf(Request).qa = function () {
  return this.name;
};
protoOf(Request).ra = function () {
  return this.argument;
};
protoOf(Request).w8 = function () {
  return this.name;
};
protoOf(Request).x8 = function () {
  return this.argument;
};
protoOf(Request).sa = function (name, argument) {
  return new Request(name, argument);
};
protoOf(Request).copy = function (name, argument, $super) {
  name = name === VOID ? this.name : name;
  argument = argument === VOID ? this.argument : argument;
  return $super === VOID ? this.sa(name, argument) : $super.sa.call(this, name, argument);
};
protoOf(Request).toString = function () {
  return 'Request(' + 'name=' + this.name + ', ' + 'argument=' + this.argument + ')';
};
protoOf(Request).hashCode = function () {
  var result = getStringHashCode(this.name);
  result = imul_0(result, 31) + (this.argument == null ? 0 : getStringHashCode(this.argument)) | 0;
  return result;
};
protoOf(Request).equals = function (other) {
  if (this === other)
    return true;
  if (!(other instanceof Request))
    return false;
  if (!(this.name === other.name))
    return false;
  if (!(this.argument == other.argument))
    return false;
  return true;
};
function Evaluation$resolve($this, request) {
  var tmp;
  if (request == null) {
    return null;
  } else {
    tmp = request;
  }
  var current = tmp;
  var tmp0 = $this.va_1;
  // Inline function 'kotlin.collections.contains' call
  // Inline function 'kotlin.collections.containsKey' call
  var key = current;
  if ((isInterface(tmp0, KtMap) ? tmp0 : THROW_CCE()).k1(key))
    return $this.va_1.m1(current);
  var tmp0_0 = $this.ta_1;
  // Inline function 'kotlin.collections.contains' call
  // Inline function 'kotlin.collections.containsKey' call
  var key_0 = current.name;
  if (!(isInterface(tmp0_0, KtMap) ? tmp0_0 : THROW_CCE()).k1(key_0))
    return Evaluation$lookup($this, current);
  // Inline function 'kotlin.collections.mutableMapOf' call
  var path = LinkedHashMap$LinkedHashMap_init_$Create$();
  $l$loop: while (true) {
    var tmp0_1 = $this.va_1;
    // Inline function 'kotlin.collections.contains' call
    // Inline function 'kotlin.collections.containsKey' call
    var key_1 = current;
    if (!!(isInterface(tmp0_1, KtMap) ? tmp0_1 : THROW_CCE()).k1(key_1)) {
      break $l$loop;
    }
    var tmp1_elvis_lhs = $this.ta_1.m1(current.name);
    var tmp_0;
    if (tmp1_elvis_lhs == null) {
      return Evaluation$applyAliases($this, path, Evaluation$lookup($this, current));
    } else {
      tmp_0 = tmp1_elvis_lhs;
    }
    var alias = tmp_0;
    if (!(path.k3(current, alias) == null)) {
      // Inline function 'kotlin.collections.dropWhile' call
      var this_0 = path.i3();
      var yielding = false;
      var list = ArrayList$ArrayList_init_$Create$();
      var _iterator__ex2g4s = this_0.f();
      while (_iterator__ex2g4s.g()) {
        var item = _iterator__ex2g4s.h();
        if (yielding) {
          list.e(item);
        } else {
          if (!!item.equals(current)) {
            list.e(item);
            yielding = true;
          }
        }
      }
      var _iterator__ex2g4s_0 = list.f();
      while (_iterator__ex2g4s_0.g()) {
        var key_2 = _iterator__ex2g4s_0.h();
        path.l3(key_2);
        // Inline function 'kotlin.collections.set' call
        $this.va_1.k3(key_2, null);
      }
      return Evaluation$applyAliases($this, path, null);
    }
    var tmp2_elvis_lhs = alias.ka_1;
    var tmp_1;
    if (tmp2_elvis_lhs == null) {
      return Evaluation$applyAliases($this, path, null);
    } else {
      tmp_1 = tmp2_elvis_lhs;
    }
    current = tmp_1;
  }
  return Evaluation$applyAliases($this, path, $this.va_1.m1(current));
}
function Evaluation$applyAliases($this, path, raw) {
  var value = raw;
  var _iterator__ex2g4s = asReversed(toList(path.n1())).f();
  while (_iterator__ex2g4s.g()) {
    var _destruct__k2r9zo = _iterator__ex2g4s.h();
    // Inline function 'kotlin.collections.component1' call
    var key = _destruct__k2r9zo.i1();
    // Inline function 'kotlin.collections.component2' call
    var alias = _destruct__k2r9zo.j1();
    value = alias.la_1(value);
    var tmp0 = $this.va_1;
    // Inline function 'kotlin.collections.set' call
    var value_0 = value;
    tmp0.k3(key, value_0);
  }
  return value;
}
function Evaluation$lookup($this, request) {
  // Inline function 'kotlin.also' call
  var this_0 = $this.ua_1(request);
  // Inline function 'kotlin.collections.set' call
  $this.va_1.k3(request, this_0);
  return this_0;
}
function Evaluation(aliases, provide) {
  this.ta_1 = aliases;
  this.ua_1 = provide;
  // Inline function 'kotlin.collections.mutableMapOf' call
  this.va_1 = LinkedHashMap$LinkedHashMap_init_$Create$();
}
protoOf(Evaluation).value = function (expression) {
  return expression.la_1(Evaluation$resolve(this, expression.ka_1));
};
protoOf(Evaluation).display = function (expression) {
  var tmp0_safe_receiver = this.value(expression);
  var tmp;
  if (tmp0_safe_receiver == null) {
    tmp = null;
  } else {
    // Inline function 'kotlin.let' call
    var tmp0_elvis_lhs = tmp0_safe_receiver instanceof RichText ? tmp0_safe_receiver : null;
    tmp = tmp0_elvis_lhs == null ? new RichText(toString_1(tmp0_safe_receiver)) : tmp0_elvis_lhs;
  }
  return tmp;
};
protoOf(Evaluation).wa = function () {
  return toSet(this.va_1.i3());
};
function Placeholders$Placeholders$evaluate$lambda($direct, this$0, $recipient) {
  return function (it) {
    var tmp0_elvis_lhs = $direct.m1(it.name);
    var tmp;
    if (tmp0_elvis_lhs == null) {
      var tmp1_safe_receiver = this$0.xa_1.m1(it.name);
      tmp = tmp1_safe_receiver == null ? null : tmp1_safe_receiver.za($recipient, it.argument);
    } else {
      tmp = tmp0_elvis_lhs;
    }
    return tmp;
  };
}
function Placeholders$Placeholders$evaluateWith$lambda($lookup, this$0) {
  return function (it) {
    return $lookup.ab(it, this$0.xa_1.m1(it.name));
  };
}
function Placeholders() {
  // Inline function 'kotlin.collections.mutableMapOf' call
  this.xa_1 = LinkedHashMap$LinkedHashMap_init_$Create$();
  // Inline function 'kotlin.collections.mutableMapOf' call
  this.ya_1 = LinkedHashMap$LinkedHashMap_init_$Create$();
}
protoOf(Placeholders).bb = function (name, provider) {
  // Inline function 'kotlin.apply' call
  // Inline function 'kotlin.collections.contains' call
  // Inline function 'kotlin.collections.containsKey' call
  var this_0 = this.xa_1;
  // Inline function 'kotlin.require' call
  if (!!(isInterface(this_0, KtMap) ? this_0 : THROW_CCE()).k1(name)) {
    var message = "A provider named '" + name + "' is already registered.";
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  // Inline function 'kotlin.collections.set' call
  this.xa_1.k3(name, provider);
  return this;
};
protoOf(Placeholders).cb = function (name, expression) {
  // Inline function 'kotlin.apply' call
  // Inline function 'kotlin.collections.contains' call
  // Inline function 'kotlin.collections.containsKey' call
  var this_0 = this.ya_1;
  // Inline function 'kotlin.require' call
  if (!!(isInterface(this_0, KtMap) ? this_0 : THROW_CCE()).k1(name)) {
    var message = "An alias named '" + name + "' is already registered.";
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  // Inline function 'kotlin.collections.set' call
  this.ya_1.k3(name, expression);
  return this;
};
protoOf(Placeholders).db = function (recipient, inputs) {
  var direct = toMap(inputs);
  return new Evaluation(this.ya_1, Placeholders$Placeholders$evaluate$lambda(direct, this, recipient));
};
protoOf(Placeholders).eb = function (lookup) {
  return new Evaluation(this.ya_1, Placeholders$Placeholders$evaluateWith$lambda(lookup, this));
};
function Provider() {
}
function Lookup() {
}
function Transformation() {
}
function placeholder$lambda(it) {
  return it;
}
function constant$lambda($value) {
  return function (it) {
    return $value;
  };
}
function BrowserPlaceholders$sam$dev_tarkan_titlemanager_engine_placeholder_Provider$0(function_0) {
  this.fb_1 = function_0;
}
protoOf(BrowserPlaceholders$sam$dev_tarkan_titlemanager_engine_placeholder_Provider$0).za = function (recipient, argument) {
  return this.fb_1(recipient, argument);
};
protoOf(BrowserPlaceholders$sam$dev_tarkan_titlemanager_engine_placeholder_Provider$0).v1 = function () {
  return this.fb_1;
};
protoOf(BrowserPlaceholders$sam$dev_tarkan_titlemanager_engine_placeholder_Provider$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, Provider)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(BrowserPlaceholders$sam$dev_tarkan_titlemanager_engine_placeholder_Provider$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function Placeholders_0() {
  this.gb_1 = new Placeholders();
}
protoOf(Placeholders_0).hb = function () {
  return this.gb_1;
};
protoOf(Placeholders_0).provider = function (name, provide) {
  // Inline function 'kotlin.apply' call
  this.gb_1.bb(name, new BrowserPlaceholders$sam$dev_tarkan_titlemanager_engine_placeholder_Provider$0(provide));
  return this;
};
protoOf(Placeholders_0).alias = function (name, expression) {
  // Inline function 'kotlin.apply' call
  this.gb_1.cb(name, expression);
  return this;
};
protoOf(Placeholders_0).ib = function (recipient, inputs) {
  // Inline function 'kotlin.collections.associate' call
  var capacity = coerceAtLeast(mapCapacity(inputs.length), 16);
  // Inline function 'kotlin.collections.associateTo' call
  var destination = LinkedHashMap$LinkedHashMap_init_$Create$_0(capacity);
  var inductionVariable = 0;
  var last = inputs.length;
  while (inductionVariable < last) {
    var element = inputs[inductionVariable];
    inductionVariable = inductionVariable + 1 | 0;
    // Inline function 'kotlin.collections.plusAssign' call
    var pair = to(element.name, element.value);
    destination.k3(pair.u8_1, pair.v8_1);
  }
  return this.gb_1.db(recipient, destination);
};
protoOf(Placeholders_0).evaluate = function (recipient, inputs, $super) {
  var tmp;
  if (inputs === VOID) {
    // Inline function 'kotlin.emptyArray' call
    tmp = [];
  } else {
    tmp = inputs;
  }
  inputs = tmp;
  return $super === VOID ? this.ib(recipient, inputs) : $super.ib.call(this, recipient, inputs);
};
function mapPlaceholder(expression, transform) {
  return expression.pa(new sam$dev_tarkan_titlemanager_engine_placeholder_Transformation$0(transform));
}
function dependencies(frame) {
  // Inline function 'kotlin.collections.toTypedArray' call
  var this_0 = frame.wa();
  return copyToArray(this_0);
}
function sam$dev_tarkan_titlemanager_engine_placeholder_Transformation$0(function_0) {
  this.jb_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_placeholder_Transformation$0).ma = function (value) {
  return this.jb_1(value);
};
protoOf(sam$dev_tarkan_titlemanager_engine_placeholder_Transformation$0).v1 = function () {
  return this.jb_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_placeholder_Transformation$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, Transformation)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_placeholder_Transformation$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function AnimationFrame(content, remainingMillis) {
  this.kb_1 = content;
  this.lb_1 = remainingMillis;
  // Inline function 'kotlin.require' call
  if (!(this.lb_1 == null || compare(this.lb_1, new Long(0, 0)) > 0)) {
    var message = 'A frame delay must be positive.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
}
function AnimationDefinition$_get_prepared__6xvhph($this) {
  var tmp0 = $this.mb_1;
  var tmp = KProperty1;
  // Inline function 'kotlin.getValue' call
  getPropertyCallableRef('prepared', 1, tmp, AnimationDefinition$AnimationDefinition$_get_prepared_$ref_bxyut3(), null);
  return tmp0.j1();
}
function AnimationDefinition$AnimationDefinition$prepared$delegate$lambda($compiler) {
  return function () {
    return $compiler.nb();
  };
}
function AnimationDefinition$AnimationDefinition$_get_prepared_$ref_bxyut3() {
  return constructCallableReference(function (p0) {
    return AnimationDefinition$_get_prepared__6xvhph(p0);
  }, 1, 0, 0);
}
function AnimationDefinition(compiler) {
  this.mb_1 = lazy(AnimationDefinition$AnimationDefinition$prepared$delegate$lambda(compiler));
}
protoOf(AnimationDefinition).nb = function () {
  return AnimationDefinition$_get_prepared__6xvhph(this);
};
protoOf(AnimationDefinition).ob = function (elapsedMillis) {
  return this.nb().ob(elapsedMillis);
};
protoOf(AnimationDefinition).pb = function (startMillis) {
  return this.nb().pb(startMillis);
};
function PreparedAnimation() {
}
function AnimationInstance(animation, startMillis) {
  this.qb_1 = startMillis;
  this.rb_1 = animation;
  // Inline function 'kotlin.require' call
  if (!(compare(this.qb_1, new Long(0, 0)) >= 0)) {
    var message = 'Start time must be nonnegative.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
}
protoOf(AnimationInstance).ob = function (nowMillis) {
  var tmp0 = this.rb_1;
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.checkNotNull' call
    if (tmp0 == null) {
      var message = 'Animation is closed.';
      throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message));
    } else {
      tmp$ret$0 = tmp0;
      break $l$block;
    }
  }
  var animation = tmp$ret$0;
  // Inline function 'kotlin.require' call
  if (!(compare(nowMillis, this.qb_1) >= 0)) {
    var message_0 = 'Cannot seek before the start time.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message_0));
  }
  return animation.ob(subtract(nowMillis, this.qb_1));
};
protoOf(AnimationInstance).sb = function () {
  this.rb_1 = null;
};
function AnimationCompiler() {
}
function get_short() {
  _init_properties_AnimationEngine_kt__9pgkss();
  return short;
}
var short;
function get_qualified() {
  _init_properties_AnimationEngine_kt__9pgkss();
  return qualified;
}
var qualified;
function ExtensionPoint() {
}
var AnimationEngine$Companion$instance;
function AnimationEngine$Owner$AnimationEngine$Owner$close$lambda(this$0) {
  return function (it) {
    return it.tb_1 === this$0;
  };
}
function AnimationEngine$Owner$AnimationEngine$Owner$close$lambda_0(it) {
  return it.k();
}
var AnimationEngine$static_init_state;
function AnimationEngine$AnimationEngine_init_$Init$($this) {
  AnimationEngine.call($this, null);
  return $this;
}
function AnimationEngine$AnimationEngine_init_$Create$() {
  return AnimationEngine$AnimationEngine_init_$Init$(objectCreate(protoOf(AnimationEngine)));
}
function AnimationEngine$Companion() {
  this.vb_1 = '[a-zA-Z0-9._-]+:[a-zA-Z0-9._-]+';
}
function AnimationEngine$Entry(owner, provider) {
  this.tb_1 = owner;
  this.ub_1 = provider;
}
function AnimationEngine$entry($this, point, name) {
  AnimationEngine$checkOpen($this);
  var tmp0_safe_receiver = $this.zb_1.m1(point);
  var tmp;
  if (tmp0_safe_receiver == null) {
    tmp = null;
  } else {
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp$ret$0 = name.toLowerCase();
    tmp = tmp0_safe_receiver.m1(tmp$ret$0);
  }
  var tmp_0 = tmp;
  return tmp_0 == null || tmp_0 instanceof AnimationEngine$Entry ? tmp_0 : THROW_CCE();
}
function AnimationEngine$requireEffect($this, name, stepMillis) {
  // Inline function 'kotlin.require' call
  if (!(compare(stepMillis, new Long(0, 0)) > 0)) {
    var message = 'A step must be positive.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  var tmp0 = AnimationEngine$entry($this, $this.yb_1, name);
  var tmp$ret$2;
  $l$block: {
    // Inline function 'kotlin.requireNotNull' call
    if (tmp0 == null) {
      var message_0 = "Unknown effect '" + name + "'.";
      throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message_0));
    } else {
      tmp$ret$2 = tmp0;
      break $l$block;
    }
  }
  return tmp$ret$2;
}
function AnimationEngine$Owner($outer) {
  this.cc_1 = $outer;
  this.bc_1 = false;
}
protoOf(AnimationEngine$Owner).dc = function (id, effect, aliases) {
  this.ec(this.cc_1.yb_1, id, effect, aliases.slice());
};
protoOf(AnimationEngine$Owner).ec = function (point, id, provider, aliases) {
  AnimationEngine$checkOpen(this.cc_1);
  // Inline function 'kotlin.check' call
  if (!!this.bc_1) {
    var message = 'Owner is closed.';
    throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message));
  }
  // Inline function 'kotlin.require' call
  if (!get_qualified().g7(id)) {
    var message_0 = "Use namespace:name for '" + id + "'.";
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message_0));
  }
  var tmp2_all_receiver = get_short();
  var tmp$ret$4;
  $l$block: {
    // Inline function 'kotlin.collections.all' call
    var inductionVariable = 0;
    var last = aliases.length;
    while (inductionVariable < last) {
      var element = aliases[inductionVariable];
      inductionVariable = inductionVariable + 1 | 0;
      if (!tmp2_all_receiver.g7(element)) {
        tmp$ret$4 = false;
        break $l$block;
      }
    }
    tmp$ret$4 = true;
  }
  // Inline function 'kotlin.require' call
  if (!tmp$ret$4) {
    var message_1 = 'Use unqualified aliases.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message_1));
  }
  // Inline function 'kotlin.collections.map' call
  var this_0 = plus(listOf(id), aliases);
  // Inline function 'kotlin.collections.mapTo' call
  var destination = ArrayList$ArrayList_init_$Create$_0(collectionSizeOrDefault(this_0, 10));
  var _iterator__ex2g4s = this_0.f();
  while (_iterator__ex2g4s.g()) {
    var item = _iterator__ex2g4s.h();
    // Inline function 'kotlin.text.lowercase' call
    // Inline function 'kotlin.js.asDynamic' call
    var tmp$ret$10 = item.toLowerCase();
    destination.e(tmp$ret$10);
  }
  var names = destination;
  // Inline function 'kotlin.require' call
  if (!(distinct(names).i() === names.i())) {
    var message_2 = "Repeated alias for '" + id + "'.";
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message_2));
  }
  // Inline function 'kotlin.collections.getOrPut' call
  var this_1 = this.cc_1.zb_1;
  var value = this_1.m1(point);
  var tmp;
  if (value == null) {
    // Inline function 'kotlin.collections.mutableMapOf' call
    var answer = LinkedHashMap$LinkedHashMap_init_$Create$();
    this_1.k3(point, answer);
    tmp = answer;
  } else {
    tmp = value;
  }
  var table = tmp;
  var _iterator__ex2g4s_0 = names.f();
  while (_iterator__ex2g4s_0.g()) {
    var name = _iterator__ex2g4s_0.h();
    // Inline function 'kotlin.collections.contains' call
    // Inline function 'kotlin.collections.containsKey' call
    // Inline function 'kotlin.require' call
    if (!!(isInterface(table, KtMap) ? table : THROW_CCE()).k1(name)) {
      var message_3 = "Name '" + name + "' is already registered.";
      throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message_3));
    }
  }
  var entry = new AnimationEngine$Entry(this, provider);
  var _iterator__ex2g4s_1 = names.f();
  while (_iterator__ex2g4s_1.g()) {
    var name_0 = _iterator__ex2g4s_1.h();
    // Inline function 'kotlin.collections.set' call
    table.k3(name_0, entry);
  }
};
protoOf(AnimationEngine$Owner).sb = function () {
  if (this.bc_1)
    return Unit$instance;
  this.bc_1 = true;
  var _iterator__ex2g4s = this.cc_1.zb_1.j3().f();
  while (_iterator__ex2g4s.g()) {
    var table = _iterator__ex2g4s.h();
    var tmp = table.j3();
    removeAll(tmp, AnimationEngine$Owner$AnimationEngine$Owner$close$lambda(this));
  }
  var tmp_0 = this.cc_1.zb_1.j3();
  removeAll(tmp_0, AnimationEngine$Owner$AnimationEngine$Owner$close$lambda_0);
  // Inline function 'kotlin.collections.filter' call
  var tmp0 = this.cc_1.xb_1;
  // Inline function 'kotlin.collections.filterTo' call
  var destination = ArrayList$ArrayList_init_$Create$();
  var _iterator__ex2g4s_0 = tmp0.f();
  while (_iterator__ex2g4s_0.g()) {
    var element = _iterator__ex2g4s_0.h();
    if (element.fc_1 === this) {
      destination.e(element);
    }
  }
  // Inline function 'dev.tarkan.titlemanager.engine.animation.forEachIsolated' call
  var failure = null;
  var _iterator__ex2g4s_1 = destination.f();
  while (_iterator__ex2g4s_1.g()) {
    var item = _iterator__ex2g4s_1.h();
    try {
      item.sb();
    } catch ($p) {
      if ($p instanceof Exception) {
        var error = $p;
        var first = failure;
        if (first == null)
          failure = error;
        else {
          addSuppressed(first, error);
        }
      } else {
        throw $p;
      }
    }
  }
  var tmp0_safe_receiver = failure;
  if (tmp0_safe_receiver == null)
    null;
  else {
    // Inline function 'kotlin.let' call
    throw tmp0_safe_receiver;
  }
};
function AnimationEngine$checkOpen($this) {
  // Inline function 'kotlin.check' call
  if (!!$this.ac_1) {
    var message = 'Engine is closed.';
    throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message));
  }
  return Unit$instance;
}
function AnimationEngine$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0(function_0) {
  this.lc_1 = function_0;
}
protoOf(AnimationEngine$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0).mc = function (content, stepMillis) {
  return this.lc_1(content, stepMillis);
};
protoOf(AnimationEngine$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0).v1 = function () {
  return this.lc_1;
};
protoOf(AnimationEngine$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, AnimationEffect)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(AnimationEngine$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function AnimationEngine(scheduler) {
  this.wb_1 = scheduler;
  // Inline function 'kotlin.collections.mutableSetOf' call
  this.xb_1 = LinkedHashSet$LinkedHashSet_init_$Create$();
  this.yb_1 = new ExtensionPoint();
  // Inline function 'kotlin.collections.mutableMapOf' call
  this.zb_1 = LinkedHashMap$LinkedHashMap_init_$Create$();
  this.ac_1 = false;
  var tmp = this.nc();
  var tmp_0 = AnimationEngine$typewriter$ref();
  tmp.dc('titlemanager:typewriter', new AnimationEngine$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0(tmp_0), ['typewriter']);
}
protoOf(AnimationEngine).nc = function () {
  AnimationEngine$checkOpen(this);
  return new AnimationEngine$Owner(this);
};
protoOf(AnimationEngine).oc = function (point, name) {
  var tmp0_safe_receiver = AnimationEngine$entry(this, point, name);
  return tmp0_safe_receiver == null ? null : tmp0_safe_receiver.ub_1;
};
protoOf(AnimationEngine).pc = function (name, content, stepMillis) {
  return AnimationEngine$requireEffect(this, name, stepMillis).ub_1.mc(content, stepMillis);
};
protoOf(AnimationEngine).sb = function () {
  this.ac_1 = true;
  this.zb_1.e2();
  this.wb_1 = null;
  // Inline function 'dev.tarkan.titlemanager.engine.animation.forEachIsolated' call
  var failure = null;
  var _iterator__ex2g4s = toList(this.xb_1).f();
  while (_iterator__ex2g4s.g()) {
    var item = _iterator__ex2g4s.h();
    try {
      item.sb();
    } catch ($p) {
      if ($p instanceof Exception) {
        var error = $p;
        var first = failure;
        if (first == null)
          failure = error;
        else {
          addSuppressed(first, error);
        }
      } else {
        throw $p;
      }
    }
  }
  var tmp0_safe_receiver = failure;
  if (tmp0_safe_receiver == null)
    null;
  else {
    // Inline function 'kotlin.let' call
    throw tmp0_safe_receiver;
  }
};
function AnimationEffect() {
}
var properties_initialized_AnimationEngine_kt_rklel2;
function _init_properties_AnimationEngine_kt__9pgkss() {
  var state = properties_initialized_AnimationEngine_kt_rklel2;
  if (!state)
    return Unit$instance;
  if (state === 2)
    staticInitializationFailureWithClassName();
  properties_initialized_AnimationEngine_kt_rklel2 = 0;
  try {
    short = Regex$Regex_init_$Create$('[a-zA-Z0-9._-]+');
    qualified = Regex$Regex_init_$Create$('[a-zA-Z0-9._-]+:[a-zA-Z0-9._-]+');
  } catch ($p) {
    var reason = $p;
    properties_initialized_AnimationEngine_kt_rklel2 = 2;
    staticInitializationFailure(reason);
  }
}
function typewriter(content, stepMillis) {
  // Inline function 'kotlin.require' call
  if (!(compare(stepMillis, new Long(0, 0)) > 0)) {
    var message = 'A typewriter step must be positive.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  var tmp = typewriter$lambda(content, stepMillis);
  return new AnimationDefinition(new sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0(tmp));
}
function marquee(content, stepMillis, width) {
  // Inline function 'kotlin.require' call
  if (!(width > 0)) {
    var message = 'A marquee width must be positive.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  // Inline function 'kotlin.require' call
  if (!(compare(stepMillis, new Long(0, 0)) > 0)) {
    var message_0 = 'A marquee step must be positive.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message_0));
  }
  var tmp = marquee$lambda(content, stepMillis, width);
  return new AnimationDefinition(new sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_0(tmp));
}
function shine(content, stepMillis, base, highlight) {
  // Inline function 'kotlin.require' call
  if (!(compare(stepMillis, new Long(0, 0)) > 0)) {
    var message = 'A shine step must be positive.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  var tmp = shine$lambda(content, base, highlight, stepMillis);
  return new AnimationDefinition(new sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_1(tmp));
}
function gradient(content, stepMillis, colors) {
  // Inline function 'kotlin.require' call
  if (!(compare(stepMillis, new Long(0, 0)) > 0)) {
    var message = 'A gradient step must be positive.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  // Inline function 'kotlin.collections.isNotEmpty' call
  // Inline function 'kotlin.collections.isEmpty' call
  // Inline function 'kotlin.require' call
  if (!!(colors.length === 0)) {
    var message_0 = 'A gradient needs a palette.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message_0));
  }
  // Inline function 'kotlin.collections.map' call
  // Inline function 'kotlin.collections.mapTo' call
  var destination = ArrayList$ArrayList_init_$Create$_0(colors.length);
  var inductionVariable = 0;
  var last = colors.length;
  while (inductionVariable < last) {
    var item = colors[inductionVariable];
    inductionVariable = inductionVariable + 1 | 0;
    var tmp$ret$8 = empty().withColor(item);
    destination.e(tmp$ret$8);
  }
  var palette = destination;
  var tmp = gradient$lambda(content, palette, stepMillis);
  return new AnimationDefinition(new sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_2(tmp));
}
function still(content) {
  var frame = new AnimationFrame(content, null);
  var tmp = still$lambda(frame);
  return new sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0(tmp);
}
function cyclicHolds(_this__u8e3s4) {
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.collections.indexOfFirst' call
    var index = 0;
    var _iterator__ex2g4s = _this__u8e3s4.f();
    while (_iterator__ex2g4s.g()) {
      var item = _iterator__ex2g4s.h();
      if (!equals(item, last(_this__u8e3s4))) {
        tmp$ret$0 = index;
        break $l$block;
      }
      index = index + 1 | 0;
    }
    tmp$ret$0 = -1;
  }
  var length = tmp$ret$0;
  if (length < 0)
    return null;
  var holds = new Int32Array(_this__u8e3s4.i());
  var inductionVariable = _this__u8e3s4.i() - 1 | 0;
  if (0 <= inductionVariable)
    do {
      var i = inductionVariable;
      inductionVariable = inductionVariable + -1 | 0;
      if (i < get_lastIndex(_this__u8e3s4) && !equals(_this__u8e3s4.j(i), _this__u8e3s4.j(i + 1 | 0)))
        length = 0;
      length = length + 1 | 0;
      holds[i] = length;
    }
     while (0 <= inductionVariable);
  return holds;
}
function cycle(count, step, render, hold) {
  var tmp = cycle$lambda(step, count, render, hold);
  return new sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_0(tmp);
}
function under(_this__u8e3s4, style) {
  return new RichText(VOID, style, listOf(_this__u8e3s4));
}
function remaining(step, elapsed, hold) {
  var delay = subtract(step, modulo(elapsed, step));
  var extra = hold - 1 | 0;
  return compare(fromInt(extra), divide(subtract(new Long(-1, 2147483647), delay), step)) <= 0 ? add(delay, multiply(numberToLong(extra), step)) : null;
}
function sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0(function_0) {
  this.qc_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0).nb = function () {
  return this.qc_1();
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0).v1 = function () {
  return this.qc_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, AnimationCompiler)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_0(function_0) {
  this.rc_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_0).nb = function () {
  return this.rc_1();
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_0).v1 = function () {
  return this.rc_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, AnimationCompiler)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_0).hashCode = function () {
  return hashCode_0(this.v1());
};
function sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_1(function_0) {
  this.sc_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_1).nb = function () {
  return this.sc_1();
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_1).v1 = function () {
  return this.sc_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_1).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, AnimationCompiler)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_1).hashCode = function () {
  return hashCode_0(this.v1());
};
function sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_2(function_0) {
  this.tc_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_2).nb = function () {
  return this.tc_1();
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_2).v1 = function () {
  return this.tc_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_2).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, AnimationCompiler)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0_2).hashCode = function () {
  return hashCode_0(this.v1());
};
function sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0(function_0) {
  this.uc_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).ob = function (elapsedMillis) {
  return this.uc_1(elapsedMillis);
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).v1 = function () {
  return this.uc_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, PreparedAnimation)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_0(function_0) {
  this.vc_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_0).ob = function (elapsedMillis) {
  return this.vc_1(elapsedMillis);
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_0).v1 = function () {
  return this.vc_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, PreparedAnimation)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_0).hashCode = function () {
  return hashCode_0(this.v1());
};
function sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_1(function_0) {
  this.wc_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_1).ob = function (elapsedMillis) {
  return this.wc_1(elapsedMillis);
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_1).v1 = function () {
  return this.wc_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_1).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, PreparedAnimation)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_1).hashCode = function () {
  return hashCode_0(this.v1());
};
function typewriter$lambda$lambda($stepMillis, $units, $complete) {
  return function (elapsedMillis) {
    // Inline function 'kotlin.require' call
    if (!(compare(elapsedMillis, new Long(0, 0)) >= 0)) {
      var message = 'Elapsed time must be nonnegative.';
      throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
    }
    var count = EffectFrames$instance.yc(divide(elapsedMillis, $stepMillis), $units.i());
    var tmp;
    if (count >= $units.i()) {
      tmp = $complete;
    } else {
      var prefix = new RichText(VOID, VOID, $units.h1(0, count));
      tmp = new AnimationFrame(prefix, subtract($stepMillis, modulo(elapsedMillis, $stepMillis)));
    }
    return tmp;
  };
}
function typewriter$lambda($content, $stepMillis) {
  return function () {
    var units = $content.ga();
    var complete = new AnimationFrame($content, null);
    var tmp = typewriter$lambda$lambda($stepMillis, units, complete);
    return new sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_1(tmp);
  };
}
function invoke$window(units, $width, index) {
  return EffectFrames$instance.ad(units, EffectFrames$instance.zc(index, $width));
}
function marquee$lambda$window$ref($units, $width) {
  return constructCallableReference(function (p0) {
    return invoke$window($units, $width, p0);
  }, 1, 0, 1, 'window', [$units, $width]);
}
function marquee$lambda$lambda($holds, $width) {
  return function (index) {
    return coerceAtLeast(($holds[index] - $width | 0) + 1 | 0, 1);
  };
}
function marquee$lambda($content, $stepMillis, $width) {
  return function () {
    var units = $content.ga();
    if (units.k()) {
      return still($content);
    }
    var tmp0_elvis_lhs = cyclicHolds(units);
    var tmp;
    if (tmp0_elvis_lhs == null) {
      return still(invoke$window(units, $width, 0));
    } else {
      tmp = tmp0_elvis_lhs;
    }
    var holds = tmp;
    var tmp_0 = units.i();
    var tmp_1 = marquee$lambda$window$ref(units, $width);
    return cycle(tmp_0, $stepMillis, tmp_1, marquee$lambda$lambda(holds, $width));
  };
}
function sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_2(function_0) {
  this.bd_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_2).ob = function (elapsedMillis) {
  return this.bd_1(elapsedMillis);
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_2).v1 = function () {
  return this.bd_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_2).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, PreparedAnimation)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_2).hashCode = function () {
  return hashCode_0(this.v1());
};
function shine$lambda$lambda($stepMillis, $lastChange, $complete, $normal, $bright, $holds) {
  return function (elapsed) {
    // Inline function 'kotlin.require' call
    if (!(compare(elapsed, new Long(0, 0)) >= 0)) {
      var message = 'Elapsed time must be nonnegative.';
      throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
    }
    var step = divide(elapsed, $stepMillis);
    if (compare(step, fromInt($lastChange)) >= 0) {
      return $complete;
    }
    var index = convertToInt(step);
    var band = EffectFrames$instance.cd(index);
    // Inline function 'kotlin.collections.mapIndexed' call
    var this_0 = $normal;
    // Inline function 'kotlin.collections.mapIndexedTo' call
    var destination = ArrayList$ArrayList_init_$Create$_0(collectionSizeOrDefault(this_0, 10));
    var index_0 = 0;
    var _iterator__ex2g4s = this_0.f();
    while (_iterator__ex2g4s.g()) {
      var item = _iterator__ex2g4s.h();
      var _unary__edvuaz = index_0;
      index_0 = _unary__edvuaz + 1 | 0;
      var i = checkIndexOverflow(_unary__edvuaz);
      var tmp;
      var containsLower = band.k8_1;
      if (i <= band.l8_1 ? containsLower <= i : false) {
        tmp = $bright.j(i);
      } else {
        tmp = item;
      }
      var tmp$ret$4 = tmp;
      destination.e(tmp$ret$4);
    }
    var frame = new RichText(VOID, VOID, destination);
    return new AnimationFrame(frame, remaining($stepMillis, elapsed, $holds[index]));
  };
}
function shine$lambda($content, $base, $highlight, $stepMillis) {
  return function () {
    var units = $content.ga();
    if (units.k()) {
      return still($content);
    }
    // Inline function 'kotlin.collections.map' call
    // Inline function 'kotlin.collections.mapTo' call
    var destination = ArrayList$ArrayList_init_$Create$_0(collectionSizeOrDefault(units, 10));
    var _iterator__ex2g4s = units.f();
    while (_iterator__ex2g4s.g()) {
      var item = _iterator__ex2g4s.h();
      var tmp$ret$2 = under(item, $base);
      destination.e(tmp$ret$2);
    }
    var normal = destination;
    var resting = new RichText(VOID, VOID, normal);
    if ($base.equals($highlight)) {
      return still(resting);
    }
    // Inline function 'kotlin.collections.map' call
    // Inline function 'kotlin.collections.mapTo' call
    var destination_0 = ArrayList$ArrayList_init_$Create$_0(collectionSizeOrDefault(units, 10));
    var _iterator__ex2g4s_0 = units.f();
    while (_iterator__ex2g4s_0.g()) {
      var item_0 = _iterator__ex2g4s_0.h();
      var tmp$ret$5 = under(item_0, $highlight);
      destination_0.e(tmp$ret$5);
    }
    var bright = destination_0;
    var width = 3;
    var holds = new Int32Array(units.i() + width | 0);
    var inductionVariable = 0;
    var last = units.i() - 1 | 0;
    if (inductionVariable <= last) {
      do {
        var i = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        if (!equals(normal.j(i).fa(), bright.j(i).fa())) {
          holds[i] = 1;
          holds[i + width | 0] = 1;
        }
      }
       while (inductionVariable <= last);
    }
    var tmp$ret$6;
    $l$block: {
      // Inline function 'kotlin.collections.indexOfLast' call
      var inductionVariable_0 = holds.length - 1 | 0;
      if (0 <= inductionVariable_0)
        do {
          var index = inductionVariable_0;
          inductionVariable_0 = inductionVariable_0 + -1 | 0;
          if (!(holds[index] === 0)) {
            tmp$ret$6 = index;
            break $l$block;
          }
        }
         while (0 <= inductionVariable_0);
      tmp$ret$6 = -1;
    }
    var lastChange = tmp$ret$6 + 1 | 0;
    if (lastChange === 0) {
      return still(resting);
    }
    var inductionVariable_1 = lastChange - 2 | 0;
    if (0 <= inductionVariable_1) {
      do {
        var i_0 = inductionVariable_1;
        inductionVariable_1 = inductionVariable_1 + -1 | 0;
        if (holds[i_0] === 0) {
          holds[i_0] = holds[i_0 + 1 | 0] + 1 | 0;
        }
      }
       while (0 <= inductionVariable_1);
    }
    var complete = new AnimationFrame(resting, null);
    var tmp = shine$lambda$lambda($stepMillis, lastChange, complete, normal, bright, holds);
    return new sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_2(tmp);
  };
}
function invoke$frame(units, palette, index) {
  return EffectFrames$instance.dd(units, palette, index);
}
function gradient$lambda$frame$ref($units, $palette) {
  return constructCallableReference(function (p0) {
    return invoke$frame($units, $palette, p0);
  }, 1, 0, 2, 'frame', [$units, $palette]);
}
function gradient$lambda$lambda($active, $holds, $palette) {
  return function (index) {
    // Inline function 'kotlin.collections.minOf' call
    var iterator = $active.f();
    if (!iterator.g())
      throw NoSuchElementException$NoSuchElementException_init_$Create$();
    var it = iterator.h();
    var minValue = $holds[EffectFrames$instance.ed(index, it, $palette.i())];
    while (iterator.g()) {
      var it_0 = iterator.h();
      var v = $holds[EffectFrames$instance.ed(index, it_0, $palette.i())];
      if (compareTo(minValue, v) > 0) {
        minValue = v;
      }
    }
    return minValue;
  };
}
function gradient$lambda($content, $palette, $stepMillis) {
  return function () {
    var units = $content.ga();
    // Inline function 'kotlin.collections.filter' call
    var tmp0 = get_indices(units);
    // Inline function 'kotlin.collections.filterTo' call
    var destination = ArrayList$ArrayList_init_$Create$();
    var inductionVariable = tmp0.k8_1;
    var last = tmp0.l8_1;
    if (inductionVariable <= last)
      do {
        var element = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        var i = element;
        var tmp0_0 = units.j(i).fa();
        var tmp$ret$3;
        $l$block_0: {
          // Inline function 'kotlin.collections.any' call
          var tmp;
          if (isInterface(tmp0_0, Collection)) {
            tmp = tmp0_0.k();
          } else {
            tmp = false;
          }
          if (tmp) {
            tmp$ret$3 = false;
            break $l$block_0;
          }
          var _iterator__ex2g4s = tmp0_0.f();
          while (_iterator__ex2g4s.g()) {
            var element_0 = _iterator__ex2g4s.h();
            if (element_0.style.color == null) {
              tmp$ret$3 = true;
              break $l$block_0;
            }
          }
          tmp$ret$3 = false;
        }
        if (tmp$ret$3) {
          destination.e(element);
        }
      }
       while (!(element === last));
    var active = destination;
    if (active.k()) {
      return still($content);
    }
    var tmp0_elvis_lhs = cyclicHolds($palette);
    var tmp_0;
    if (tmp0_elvis_lhs == null) {
      return still(invoke$frame(units, $palette, 0));
    } else {
      tmp_0 = tmp0_elvis_lhs;
    }
    var holds = tmp_0;
    var tmp_1 = $palette.i();
    var tmp_2 = gradient$lambda$frame$ref(units, $palette);
    return cycle(tmp_1, $stepMillis, tmp_2, gradient$lambda$lambda(active, holds, $palette));
  };
}
function still$lambda($frame) {
  return function (elapsed) {
    // Inline function 'kotlin.require' call
    if (!(compare(elapsed, new Long(0, 0)) >= 0)) {
      var message = 'Elapsed time must be nonnegative.';
      throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
    }
    return $frame;
  };
}
function cycle$lambda($step, $count, $render, $hold) {
  return function (elapsed) {
    // Inline function 'kotlin.require' call
    if (!(compare(elapsed, new Long(0, 0)) >= 0)) {
      var message = 'Elapsed time must be nonnegative.';
      throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
    }
    var tmp0 = divide(elapsed, $step);
    // Inline function 'kotlin.Long.rem' call
    var other = $count;
    var tmp$ret$2 = modulo(tmp0, fromInt(other));
    var index = convertToInt(tmp$ret$2);
    return new AnimationFrame($render(index), remaining($step, elapsed, $hold(index)));
  };
}
function AnimationEngine$typewriter$ref() {
  return constructCallableReference(function (p0, p1) {
    return typewriter(p0, p1);
  }, 2, 0, 3, 'typewriter');
}
var EffectFrames$instance;
function EffectFrames() {
  this.xc_1 = 3;
}
protoOf(EffectFrames).fd = function (step, size, reverse) {
  // Inline function 'kotlin.comparisons.minOf' call
  var b = fromInt(size);
  var tmp$ret$0 = compare(step, b) <= 0 ? step : b;
  var count = convertToInt(tmp$ret$0);
  return reverse ? size - count | 0 : count;
};
protoOf(EffectFrames).yc = function (step, size, reverse, $super) {
  reverse = reverse === VOID ? false : reverse;
  return $super === VOID ? this.fd(step, size, reverse) : $super.fd.call(this, step, size, reverse);
};
protoOf(EffectFrames).zc = function (index, width) {
  return until(index, index + width | 0);
};
protoOf(EffectFrames).ad = function (units, range) {
  // Inline function 'kotlin.collections.buildList' call
  // Inline function 'kotlin.collections.buildListInternal' call
  // Inline function 'kotlin.apply' call
  var this_0 = ArrayList$ArrayList_init_$Create$();
  var tmp2 = range.k8_1;
  var tmp4 = (range.l8_1 - range.k8_1 | 0) + 1 | 0;
  var tmp6 = units.i();
  $l$block: {
    // Inline function 'dev.tarkan.titlemanager.engine.animation.internal.EffectFrames.marqueeSpans' call
    if (tmp6 === 0) {
      break $l$block;
    }
    var from = tmp2;
    var left = tmp4;
    while (left > 0) {
      var tmp0 = left;
      // Inline function 'kotlin.comparisons.minOf' call
      var b = tmp6 - from | 0;
      var count = Math.min(tmp0, b);
      var start = from;
      // Inline function 'kotlin.repeat' call
      var inductionVariable = 0;
      if (inductionVariable < count)
        do {
          var index = inductionVariable;
          inductionVariable = inductionVariable + 1 | 0;
          this_0.e(units.j(start + index | 0));
        }
         while (inductionVariable < count);
      left = left - count | 0;
      from = 0;
    }
  }
  var tmp$ret$0 = this_0.s3();
  return new RichText(VOID, VOID, tmp$ret$0);
};
protoOf(EffectFrames).cd = function (index) {
  return until(index - 3 | 0, index);
};
protoOf(EffectFrames).ed = function (index, offset, size) {
  return (index + offset | 0) % size | 0;
};
protoOf(EffectFrames).dd = function (units, palette, index) {
  // Inline function 'kotlin.collections.mapIndexed' call
  // Inline function 'kotlin.collections.mapIndexedTo' call
  var destination = ArrayList$ArrayList_init_$Create$_0(collectionSizeOrDefault(units, 10));
  var index_0 = 0;
  var _iterator__ex2g4s = units.f();
  while (_iterator__ex2g4s.g()) {
    var item = _iterator__ex2g4s.h();
    var _unary__edvuaz = index_0;
    index_0 = _unary__edvuaz + 1 | 0;
    var offset = checkIndexOverflow(_unary__edvuaz);
    var tmp$ret$2 = new RichText(VOID, palette.j(EffectFrames$instance.ed(index, offset, palette.i())), listOf(item));
    destination.e(tmp$ret$2);
  }
  return new RichText(VOID, VOID, destination);
};
function typewriter_0(content, stepMillis) {
  return new Animation(typewriter(content, millis(stepMillis)));
}
function marquee_0(content, stepMillis, width) {
  // Inline function 'kotlin.require' call
  if (!(width === numberToInt(width))) {
    var message = 'Use a whole 32-bit width.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  return new Animation(marquee(content, millis(stepMillis), numberToInt(width)));
}
function shine_0(content, stepMillis, base, highlight) {
  return new Animation(shine(content, millis(stepMillis), base, highlight));
}
function gradient_0(content, stepMillis, colors) {
  return new Animation(gradient(content, millis(stepMillis), colors));
}
function Animation(definition) {
  this.gd_1 = definition;
}
protoOf(Animation).prepare = function () {
  this.gd_1.nb();
  return this;
};
protoOf(Animation).frameAt = function (elapsedMillis) {
  return Frame$Frame_init_$Create$(this.gd_1.ob(millis(elapsedMillis)));
};
protoOf(Animation).startAt = function (startMillis) {
  return new Playback(this.gd_1.pb(millis(startMillis)));
};
function Playback(instance) {
  this.hd_1 = instance;
}
protoOf(Playback).frameAt = function (nowMillis) {
  return Frame$Frame_init_$Create$(this.hd_1.ob(millis(nowMillis)));
};
protoOf(Playback).close = function () {
  return this.hd_1.sb();
};
function Frame$Frame_init_$Init$(frame, $this) {
  var tmp0_safe_receiver = frame.lb_1;
  Frame.call($this, frame.kb_1, tmp0_safe_receiver == null ? null : toNumber(tmp0_safe_receiver));
  return $this;
}
function Frame$Frame_init_$Create$(frame) {
  return Frame$Frame_init_$Init$(frame, objectCreate(protoOf(Frame)));
}
function Frame(content, remainingMillis) {
  this.content = content;
  this.remainingMillis = remainingMillis;
}
protoOf(Frame).id = function () {
  return this.content;
};
protoOf(Frame).jd = function () {
  return this.remainingMillis;
};
function AnimationEngine_0() {
  this.kd_1 = AnimationEngine$AnimationEngine_init_$Create$();
}
protoOf(AnimationEngine_0).ld = function () {
  return this.kd_1;
};
protoOf(AnimationEngine_0).owner = function () {
  return new AnimationOwner(this.kd_1.nc());
};
protoOf(AnimationEngine_0).define = function (name, content, stepMillis) {
  return new Animation(this.kd_1.pc(name, content, millis(stepMillis)));
};
protoOf(AnimationEngine_0).find = function (point, name) {
  return this.kd_1.oc(point, name);
};
protoOf(AnimationEngine_0).close = function () {
  return this.kd_1.sb();
};
function AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0(function_0) {
  this.md_1 = function_0;
}
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).ob = function (elapsedMillis) {
  return this.md_1(elapsedMillis);
};
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).v1 = function () {
  return this.md_1;
};
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, PreparedAnimation)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0(function_0) {
  this.nd_1 = function_0;
}
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0).nb = function () {
  return this.nd_1();
};
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0).v1 = function () {
  return this.nd_1;
};
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, AnimationCompiler)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0(function_0) {
  this.od_1 = function_0;
}
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0).mc = function (content, stepMillis) {
  return this.od_1(content, stepMillis);
};
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0).v1 = function () {
  return this.od_1;
};
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, AnimationEffect)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function AnimationOwner$AnimationOwner$effect$lambda$lambda$lambda($sample) {
  return function (elapsed) {
    var frame = $sample(toNumber(elapsed));
    var tmp0_safe_receiver = frame.remainingMillis;
    return new AnimationFrame(frame.content, tmp0_safe_receiver == null ? null : millis(tmp0_safe_receiver));
  };
}
function AnimationOwner$AnimationOwner$effect$lambda$lambda($prepare, $content, $step) {
  return function () {
    var sample = $prepare($content, toNumber($step));
    var tmp = AnimationOwner$AnimationOwner$effect$lambda$lambda$lambda(sample);
    return new AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0(tmp);
  };
}
function AnimationOwner$AnimationOwner$effect$lambda($prepare) {
  return function (content, step) {
    var tmp = AnimationOwner$AnimationOwner$effect$lambda$lambda($prepare, content, step);
    return new AnimationDefinition(new AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationCompiler$0(tmp));
  };
}
function AnimationOwner(owner) {
  this.pd_1 = owner;
}
protoOf(AnimationOwner).qd = function (id, prepare, aliases) {
  var tmp = AnimationOwner$AnimationOwner$effect$lambda(prepare);
  var effect = new AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_AnimationEffect$0(tmp);
  this.pd_1.dc(id, effect, aliases.slice());
};
protoOf(AnimationOwner).effect = function (id, prepare, aliases, $super) {
  var tmp;
  if (aliases === VOID) {
    // Inline function 'kotlin.emptyArray' call
    tmp = [];
  } else {
    tmp = aliases;
  }
  aliases = tmp;
  var tmp_0;
  if ($super === VOID) {
    this.qd(id, prepare, aliases);
    tmp_0 = Unit$instance;
  } else {
    tmp_0 = $super.qd.call(this, id, prepare, aliases);
  }
  return tmp_0;
};
protoOf(AnimationOwner).rd = function (point, id, provider, aliases) {
  this.pd_1.ec(point, id, provider, aliases.slice());
};
protoOf(AnimationOwner).register = function (point, id, provider, aliases, $super) {
  var tmp;
  if (aliases === VOID) {
    // Inline function 'kotlin.emptyArray' call
    tmp = [];
  } else {
    tmp = aliases;
  }
  aliases = tmp;
  var tmp_0;
  if ($super === VOID) {
    this.rd(point, id, provider, aliases);
    tmp_0 = Unit$instance;
  } else {
    tmp_0 = $super.rd.call(this, point, id, provider, aliases);
  }
  return tmp_0;
};
protoOf(AnimationOwner).close = function () {
  return this.pd_1.sb();
};
function millis(_this__u8e3s4) {
  var tmp = ensureNotNull(Number.isSafeInteger(_this__u8e3s4));
  // Inline function 'kotlin.require' call
  if (!(typeof tmp === 'boolean' ? tmp : THROW_CCE())) {
    var message = 'Use safe integer milliseconds.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  return numberToLong(_this__u8e3s4);
}
function Content() {
}
function Playback$Watch$sample($this) {
  if (equalsLong($this.yd_1.ud_1, $this.ee_1.me_1)) {
    // Inline function 'kotlin.checkNotNull' call
    var tmp0 = $this.yd_1.vd_1;
    var tmp$ret$1;
    $l$block: {
      // Inline function 'kotlin.checkNotNull' call
      if (tmp0 == null) {
        var message = 'Required value was null.';
        throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message));
      } else {
        tmp$ret$1 = tmp0;
        break $l$block;
      }
    }
    return tmp$ret$1;
  }
  // Inline function 'kotlin.collections.mutableSetOf' call
  var current = LinkedHashSet$LinkedHashSet_init_$Create$();
  $this.ae_1 = current;
  var tmp = Playback$Watch$Playback$Watch$sample$lambda($this, $this.ee_1, current);
  var inputs = $this.ee_1.fe_1.eb(new Playback$Watch$sam$dev_tarkan_titlemanager_engine_placeholder_Lookup$0(tmp));
  var frame = $this.xd_1.u8_1.sd(subtract($this.ee_1.me_1, $this.xd_1.v8_1), inputs);
  if ($this.ae_1.k()) {
    $this.yd_1.ud_1 = $this.ee_1.me_1;
    $this.yd_1.vd_1 = frame;
  }
  return frame;
}
function Playback$Watch$sam$dev_tarkan_titlemanager_engine_placeholder_Lookup$0(function_0) {
  this.ne_1 = function_0;
}
protoOf(Playback$Watch$sam$dev_tarkan_titlemanager_engine_placeholder_Lookup$0).ab = function (request, provider) {
  return this.ne_1(request, provider);
};
protoOf(Playback$Watch$sam$dev_tarkan_titlemanager_engine_placeholder_Lookup$0).v1 = function () {
  return this.ne_1;
};
protoOf(Playback$Watch$sam$dev_tarkan_titlemanager_engine_placeholder_Lookup$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, Lookup)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(Playback$Watch$sam$dev_tarkan_titlemanager_engine_placeholder_Lookup$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function Playback$Watch$Playback$Watch$sample$lambda(this$0, this$1, $current) {
  return function (request, provider) {
    var input = to(this$0.wd_1, request);
    // Inline function 'kotlin.collections.getOrPut' call
    var this_0 = this$1.ie_1;
    var value = this_0.m1(input);
    var tmp;
    if (value == null) {
      // Inline function 'kotlin.apply' call
      var this_1 = new Playback$Source(this$1, input, provider);
      this_1.ue();
      var answer = this_1;
      this_0.k3(input, answer);
      tmp = answer;
    } else {
      tmp = value;
    }
    var source = tmp;
    $current.e(source);
    source.qe_1.e(this$0);
    return source.se_1;
  };
}
function Playback$deliver($this, pending, errors) {
  errors = errors === VOID ? new Playback$Errors() : errors;
  var _iterator__ex2g4s = pending.f();
  while (_iterator__ex2g4s.g()) {
    var watch = _iterator__ex2g4s.h();
    // Inline function 'dev.tarkan.titlemanager.engine.playback.Playback$Errors.attempt' call
    try {
      watch.ve();
    } catch ($p) {
      if ($p instanceof Exception) {
        var error = $p;
        var first = errors.we_1;
        if (first == null)
          errors.we_1 = error;
        else {
          addSuppressed(first, error);
        }
      } else {
        throw $p;
      }
    }
  }
  var tmp0_safe_receiver = errors.we_1;
  if (tmp0_safe_receiver == null)
    null;
  else {
    // Inline function 'kotlin.let' call
    throw tmp0_safe_receiver;
  }
}
function Playback$Errors() {
  this.we_1 = null;
}
function Playback$deadline($this, delay) {
  var tmp;
  if (delay == null) {
    tmp = null;
  } else {
    // Inline function 'kotlin.takeIf' call
    var tmp_0;
    if (compare(delay, subtract(new Long(-1, 2147483647), $this.me_1)) <= 0) {
      tmp_0 = delay;
    } else {
      tmp_0 = null;
    }
    tmp = tmp_0;
  }
  var tmp1_safe_receiver = tmp;
  return tmp1_safe_receiver == null ? null : add(tmp1_safe_receiver, $this.me_1);
}
function Playback$Source($outer, key, provider) {
  this.te_1 = $outer;
  this.oe_1 = key;
  this.pe_1 = provider;
  // Inline function 'kotlin.collections.mutableSetOf' call
  this.qe_1 = LinkedHashSet$LinkedHashSet_init_$Create$();
  this.re_1 = null;
  this.se_1 = null;
}
protoOf(Playback$Source).ue = function () {
  var _destruct__k2r9zo = this.oe_1;
  var recipient = _destruct__k2r9zo.w8();
  var request = _destruct__k2r9zo.x8();
  var interval = this.te_1.ge_1.xe(recipient, request);
  // Inline function 'kotlin.require' call
  if (!(interval == null || compare(interval, new Long(0, 0)) > 0)) {
    var message = 'A refresh interval must be positive.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  var tmp0_safe_receiver = this.pe_1;
  var next = tmp0_safe_receiver == null ? null : tmp0_safe_receiver.za(recipient, request.argument);
  this.re_1 = Playback$deadline(this.te_1, interval);
  if (this.re_1 == null)
    this.te_1.le_1.b2(this);
  else
    this.te_1.le_1.e(this);
  var changed = !equals(next, this.se_1);
  this.se_1 = next;
  return changed;
};
protoOf(Playback$Source).ye = function (watch) {
  this.qe_1.b2(watch);
  if (this.qe_1.k()) {
    this.te_1.le_1.b2(this);
    this.te_1.ie_1.l3(this.oe_1);
  }
};
function Playback$Handle(active) {
  this.ze_1 = active;
}
protoOf(Playback$Handle).sb = function () {
  var tmp0_safe_receiver = this.ze_1;
  if (tmp0_safe_receiver == null)
    null;
  else {
    tmp0_safe_receiver.sb();
  }
};
function Playback$Timeline() {
  this.td_1 = 0;
  this.ud_1 = new Long(-1, -1);
  this.vd_1 = null;
}
function Playback$Watch($outer, recipient, key, timeline, observer) {
  this.ee_1 = $outer;
  this.wd_1 = recipient;
  this.xd_1 = key;
  this.yd_1 = timeline;
  this.zd_1 = observer;
  this.ae_1 = emptySet();
  this.be_1 = null;
  this.ce_1 = new Playback$Handle(this);
  this.de_1 = null;
}
protoOf(Playback$Watch).ve = function () {
  if (this.ce_1.ze_1 == null)
    return Unit$instance;
  var old = this.ae_1;
  this.ae_1 = emptySet();
  try {
    var frame = Playback$Watch$sample(this);
    this.be_1 = Playback$deadline(this.ee_1, frame.lb_1);
    if (this.be_1 == null)
      this.ee_1.ke_1.b2(this);
    else
      this.ee_1.ke_1.e(this);
    if (!equals(this.de_1, frame.kb_1)) {
      this.de_1 = frame.kb_1;
      this.zd_1.af(frame.kb_1);
    }
  } catch ($p) {
    if ($p instanceof Error) {
      var error = $p;
      this.sb();
      throw error;
    } else {
      throw $p;
    }
  }
  finally {
    var _iterator__ex2g4s = old.f();
    while (_iterator__ex2g4s.g()) {
      var source = _iterator__ex2g4s.h();
      if (!this.ae_1.p(source)) {
        source.ye(this);
      }
    }
  }
};
protoOf(Playback$Watch).sb = function () {
  if (this.ce_1.ze_1 == null)
    return Unit$instance;
  this.ce_1.ze_1 = null;
  var watches = getValue(this.ee_1.he_1, this.wd_1);
  watches.b2(this);
  if (watches.k()) {
    this.ee_1.he_1.l3(this.wd_1);
  }
  var _iterator__ex2g4s = this.ae_1.f();
  while (_iterator__ex2g4s.g()) {
    var source = _iterator__ex2g4s.h();
    source.ye(this);
  }
  this.ee_1.ke_1.b2(this);
  var _receiver__tnumb7 = this.yd_1;
  _receiver__tnumb7.td_1 = _receiver__tnumb7.td_1 - 1 | 0;
  if (_receiver__tnumb7.td_1 === 0) {
    this.ee_1.je_1.l3(this.xd_1);
  }
};
function Playback_0(registry, freshness) {
  this.fe_1 = registry;
  this.ge_1 = freshness;
  // Inline function 'kotlin.collections.mutableMapOf' call
  this.he_1 = LinkedHashMap$LinkedHashMap_init_$Create$();
  // Inline function 'kotlin.collections.mutableMapOf' call
  this.ie_1 = LinkedHashMap$LinkedHashMap_init_$Create$();
  // Inline function 'kotlin.collections.mutableMapOf' call
  this.je_1 = LinkedHashMap$LinkedHashMap_init_$Create$();
  // Inline function 'kotlin.collections.mutableSetOf' call
  this.ke_1 = LinkedHashSet$LinkedHashSet_init_$Create$();
  // Inline function 'kotlin.collections.mutableSetOf' call
  this.le_1 = LinkedHashSet$LinkedHashSet_init_$Create$();
  this.me_1 = new Long(0, 0);
}
protoOf(Playback_0).bf = function () {
  if (this.ke_1.k() && this.le_1.k())
    return null;
  var tmp0 = this.ke_1;
  var tmp$ret$0;
  $l$block: {
    // Inline function 'kotlin.collections.minOfOrNull' call
    var iterator = tmp0.f();
    if (!iterator.g()) {
      tmp$ret$0 = null;
      break $l$block;
    }
    // Inline function 'kotlin.checkNotNull' call
    var tmp0_0 = iterator.h().be_1;
    var tmp$ret$3;
    $l$block_0: {
      // Inline function 'kotlin.checkNotNull' call
      if (tmp0_0 == null) {
        var message = 'Required value was null.';
        throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message));
      } else {
        tmp$ret$3 = tmp0_0;
        break $l$block_0;
      }
    }
    var minValue = tmp$ret$3;
    while (iterator.g()) {
      // Inline function 'kotlin.checkNotNull' call
      var tmp0_1 = iterator.h().be_1;
      var tmp$ret$7;
      $l$block_1: {
        // Inline function 'kotlin.checkNotNull' call
        if (tmp0_1 == null) {
          var message_0 = 'Required value was null.';
          throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message_0));
        } else {
          tmp$ret$7 = tmp0_1;
          break $l$block_1;
        }
      }
      var v = tmp$ret$7;
      if (compareTo(minValue, v) > 0) {
        minValue = v;
      }
    }
    tmp$ret$0 = minValue;
  }
  var frame = tmp$ret$0;
  var tmp0_2 = this.le_1;
  var tmp$ret$9;
  $l$block_2: {
    // Inline function 'kotlin.collections.minOfOrNull' call
    var iterator_0 = tmp0_2.f();
    if (!iterator_0.g()) {
      tmp$ret$9 = null;
      break $l$block_2;
    }
    // Inline function 'kotlin.checkNotNull' call
    var tmp0_3 = iterator_0.h().re_1;
    var tmp$ret$12;
    $l$block_3: {
      // Inline function 'kotlin.checkNotNull' call
      if (tmp0_3 == null) {
        var message_1 = 'Required value was null.';
        throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message_1));
      } else {
        tmp$ret$12 = tmp0_3;
        break $l$block_3;
      }
    }
    var minValue_0 = tmp$ret$12;
    while (iterator_0.g()) {
      // Inline function 'kotlin.checkNotNull' call
      var tmp0_4 = iterator_0.h().re_1;
      var tmp$ret$16;
      $l$block_4: {
        // Inline function 'kotlin.checkNotNull' call
        if (tmp0_4 == null) {
          var message_2 = 'Required value was null.';
          throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message_2));
        } else {
          tmp$ret$16 = tmp0_4;
          break $l$block_4;
        }
      }
      var v_0 = tmp$ret$16;
      if (compareTo(minValue_0, v_0) > 0) {
        minValue_0 = v_0;
      }
    }
    tmp$ret$9 = minValue_0;
  }
  var lookup = tmp$ret$9;
  var tmp0_5 = frame == null ? new Long(-1, 2147483647) : frame;
  // Inline function 'kotlin.comparisons.minOf' call
  var b = lookup == null ? new Long(-1, 2147483647) : lookup;
  return compare(tmp0_5, b) <= 0 ? tmp0_5 : b;
};
protoOf(Playback_0).cf = function (recipient, content, observer) {
  var key = to(content, this.me_1);
  // Inline function 'kotlin.collections.getOrPut' call
  var this_0 = this.je_1;
  var value = this_0.m1(key);
  var tmp;
  if (value == null) {
    var answer = new Playback$Timeline();
    this_0.k3(key, answer);
    tmp = answer;
  } else {
    tmp = value;
  }
  var timeline = tmp;
  timeline.td_1 = timeline.td_1 + 1 | 0;
  var watch = new Playback$Watch(this, recipient, key, timeline, observer);
  // Inline function 'kotlin.collections.getOrPut' call
  var this_1 = this.he_1;
  var value_0 = this_1.m1(recipient);
  var tmp_0;
  if (value_0 == null) {
    // Inline function 'kotlin.collections.mutableSetOf' call
    var answer_0 = LinkedHashSet$LinkedHashSet_init_$Create$();
    this_1.k3(recipient, answer_0);
    tmp_0 = answer_0;
  } else {
    tmp_0 = value_0;
  }
  tmp_0.e(watch);
  watch.ve();
  return watch.ce_1;
};
protoOf(Playback_0).df = function (recipient) {
  var tmp0_safe_receiver = this.he_1.m1(recipient);
  var tmp1_safe_receiver = tmp0_safe_receiver == null ? null : toList(tmp0_safe_receiver);
  if (tmp1_safe_receiver == null)
    null;
  else {
    // Inline function 'kotlin.collections.forEach' call
    var _iterator__ex2g4s = tmp1_safe_receiver.f();
    while (_iterator__ex2g4s.g()) {
      var element = _iterator__ex2g4s.h();
      element.sb();
    }
  }
};
protoOf(Playback_0).ef = function (recipient, request) {
  var tmp0_elvis_lhs = this.ie_1.m1(to(recipient, request));
  var tmp;
  if (tmp0_elvis_lhs == null) {
    return Unit$instance;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  var source = tmp;
  if (source.ue()) {
    Playback$deliver(this, toList(source.qe_1));
  }
};
protoOf(Playback_0).ff = function (nowMillis) {
  // Inline function 'kotlin.require' call
  // Inline function 'kotlin.require' call
  if (!(compare(nowMillis, this.me_1) >= 0)) {
    var message = 'Failed requirement.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  this.me_1 = nowMillis;
  if (this.ke_1.k() && this.le_1.k())
    return Unit$instance;
  if (this.le_1.k()) {
    // Inline function 'kotlin.collections.filter' call
    var tmp0 = this.ke_1;
    // Inline function 'kotlin.collections.filterTo' call
    var destination = ArrayList$ArrayList_init_$Create$();
    var _iterator__ex2g4s = tmp0.f();
    while (_iterator__ex2g4s.g()) {
      var element = _iterator__ex2g4s.h();
      // Inline function 'kotlin.checkNotNull' call
      var tmp0_0 = element.be_1;
      var tmp$ret$7;
      $l$block: {
        // Inline function 'kotlin.checkNotNull' call
        if (tmp0_0 == null) {
          var message_0 = 'Required value was null.';
          throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message_0));
        } else {
          tmp$ret$7 = tmp0_0;
          break $l$block;
        }
      }
      var tmp$ret$6 = tmp$ret$7;
      if (compare(tmp$ret$6, this.me_1) <= 0) {
        destination.e(element);
      }
    }
    return Playback$deliver(this, destination);
  }
  var tmp0_1 = this.ke_1;
  // Inline function 'kotlin.collections.mutableSetOf' call
  // Inline function 'kotlin.collections.filterTo' call
  var destination_0 = LinkedHashSet$LinkedHashSet_init_$Create$();
  var _iterator__ex2g4s_0 = tmp0_1.f();
  while (_iterator__ex2g4s_0.g()) {
    var element_0 = _iterator__ex2g4s_0.h();
    // Inline function 'kotlin.checkNotNull' call
    var tmp0_2 = element_0.be_1;
    var tmp$ret$13;
    $l$block_0: {
      // Inline function 'kotlin.checkNotNull' call
      if (tmp0_2 == null) {
        var message_1 = 'Required value was null.';
        throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message_1));
      } else {
        tmp$ret$13 = tmp0_2;
        break $l$block_0;
      }
    }
    var tmp$ret$12 = tmp$ret$13;
    if (compare(tmp$ret$12, this.me_1) <= 0) {
      destination_0.e(element_0);
    }
  }
  var pending = destination_0;
  var errors = new Playback$Errors();
  // Inline function 'kotlin.collections.filter' call
  var tmp0_3 = this.le_1;
  // Inline function 'kotlin.collections.filterTo' call
  var destination_1 = ArrayList$ArrayList_init_$Create$();
  var _iterator__ex2g4s_1 = tmp0_3.f();
  while (_iterator__ex2g4s_1.g()) {
    var element_1 = _iterator__ex2g4s_1.h();
    // Inline function 'kotlin.checkNotNull' call
    var tmp0_4 = element_1.re_1;
    var tmp$ret$19;
    $l$block_1: {
      // Inline function 'kotlin.checkNotNull' call
      if (tmp0_4 == null) {
        var message_2 = 'Required value was null.';
        throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message_2));
      } else {
        tmp$ret$19 = tmp0_4;
        break $l$block_1;
      }
    }
    var tmp$ret$18 = tmp$ret$19;
    if (compare(tmp$ret$18, this.me_1) <= 0) {
      destination_1.e(element_1);
    }
  }
  var _iterator__ex2g4s_2 = destination_1.f();
  while (_iterator__ex2g4s_2.g()) {
    var source = _iterator__ex2g4s_2.h();
    // Inline function 'dev.tarkan.titlemanager.engine.playback.Playback$Errors.attempt' call
    try {
      if (source.ue()) {
        pending.o(source.qe_1);
      }
    } catch ($p) {
      if ($p instanceof Exception) {
        var error = $p;
        var first = errors.we_1;
        if (first == null)
          errors.we_1 = error;
        else {
          addSuppressed(first, error);
        }
      } else {
        throw $p;
      }
    }
  }
  Playback$deliver(this, pending, errors);
};
function Freshness() {
}
function Observer() {
}
function BrowserContent$sam$dev_tarkan_titlemanager_engine_playback_Content$0(function_0) {
  this.gf_1 = function_0;
}
protoOf(BrowserContent$sam$dev_tarkan_titlemanager_engine_playback_Content$0).sd = function (elapsedMillis, inputs) {
  return this.gf_1(elapsedMillis, inputs);
};
protoOf(BrowserContent$sam$dev_tarkan_titlemanager_engine_playback_Content$0).v1 = function () {
  return this.gf_1;
};
protoOf(BrowserContent$sam$dev_tarkan_titlemanager_engine_playback_Content$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, Content)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(BrowserContent$sam$dev_tarkan_titlemanager_engine_playback_Content$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function BrowserContent$BrowserContent$definition$lambda(this$0) {
  return function (time, inputs) {
    var sample = this$0.frameAt(toNumber(time), inputs);
    var tmp = sample.content;
    var tmp0_safe_receiver = sample.remainingMillis;
    return new AnimationFrame(tmp, tmp0_safe_receiver == null ? null : millis_0(tmp0_safe_receiver));
  };
}
function Content_0(frameAt) {
  this.frameAt = frameAt;
  var tmp = BrowserContent$BrowserContent$definition$lambda(this);
  this.hf_1 = new BrowserContent$sam$dev_tarkan_titlemanager_engine_playback_Content$0(tmp);
}
protoOf(Content_0).if = function () {
  return this.frameAt;
};
protoOf(Content_0).jf = function () {
  return this.hf_1;
};
function Subscription(watch) {
  this.kf_1 = watch;
}
protoOf(Subscription).close = function () {
  return this.kf_1.sb();
};
function ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Freshness$0(function_0) {
  this.lf_1 = function_0;
}
protoOf(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Freshness$0).xe = function (recipient, request) {
  return this.lf_1(recipient, request);
};
protoOf(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Freshness$0).v1 = function () {
  return this.lf_1;
};
protoOf(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Freshness$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, Freshness)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Freshness$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Observer$0(function_0) {
  this.mf_1 = function_0;
}
protoOf(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Observer$0).af = function (content) {
  return this.mf_1(content);
};
protoOf(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Observer$0).v1 = function () {
  return this.mf_1;
};
protoOf(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Observer$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, Observer)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Observer$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function ReactivePlayback$ReactivePlayback$playback$lambda($freshness) {
  return function (recipient, request) {
    var tmp0_safe_receiver = $freshness(recipient, request);
    return tmp0_safe_receiver == null ? null : millis_0(tmp0_safe_receiver);
  };
}
function ReactivePlayback(registry, freshness) {
  var tmp = ReactivePlayback$ReactivePlayback$playback$lambda(freshness);
  this.nf_1 = new Playback_0(registry.gb_1, new ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Freshness$0(tmp));
}
protoOf(ReactivePlayback).of = function () {
  return this.nf_1;
};
protoOf(ReactivePlayback).bf = function () {
  var tmp0_safe_receiver = this.nf_1.bf();
  return tmp0_safe_receiver == null ? null : toNumber(tmp0_safe_receiver);
};
protoOf(ReactivePlayback).watch = function (recipient, content, observer) {
  return new Subscription(this.nf_1.cf(recipient, content.hf_1, new ReactivePlayback$sam$dev_tarkan_titlemanager_engine_playback_Observer$0(observer)));
};
protoOf(ReactivePlayback).changed = function (recipient, request) {
  return this.nf_1.ef(recipient, request);
};
protoOf(ReactivePlayback).advanceTo = function (nowMillis) {
  return this.nf_1.ff(millis_0(nowMillis));
};
protoOf(ReactivePlayback).disconnect = function (recipient) {
  return this.nf_1.df(recipient);
};
function millis_0(_this__u8e3s4) {
  var tmp = ensureNotNull(Number.isSafeInteger(_this__u8e3s4));
  // Inline function 'kotlin.require' call
  if (!(typeof tmp === 'boolean' ? tmp : THROW_CCE())) {
    var message = 'Use safe integer milliseconds.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  return numberToLong(_this__u8e3s4);
}
var SupportLevel$static_init_state;
function get_empty() {
  _init_properties_SidebarDefinition_kt__ip7n37();
  return empty_0;
}
var empty_0;
function get_space() {
  _init_properties_SidebarDefinition_kt__ip7n37();
  return space;
}
var space;
function SidebarRow(text, score, value, custom) {
  this.text = text;
  this.score = score;
  this.value = value;
  this.custom = custom;
}
protoOf(SidebarRow).ba = function () {
  return this.text;
};
protoOf(SidebarRow).pf = function () {
  return this.score;
};
protoOf(SidebarRow).j1 = function () {
  return this.value;
};
protoOf(SidebarRow).qf = function () {
  return this.custom;
};
function SidebarState(heading, rows, customValues, warning) {
  this.heading = heading;
  this.rf_1 = rows;
  this.customValues = customValues;
  this.warning = warning;
}
protoOf(SidebarState).sf = function () {
  return this.heading;
};
protoOf(SidebarState).tf = function () {
  return this.rf_1;
};
protoOf(SidebarState).uf = function () {
  return this.customValues;
};
protoOf(SidebarState).vf = function () {
  return this.warning;
};
protoOf(SidebarState).wf = function () {
  return this.rf_1.i();
};
protoOf(SidebarState).row = function (index) {
  return this.rf_1.j(index);
};
function literal(text) {
  _init_properties_SidebarDefinition_kt__ip7n37();
  var frame = new AnimationFrame(text, null);
  var tmp = literal$lambda(frame);
  return new sam$dev_tarkan_titlemanager_engine_playback_Content$0(tmp);
}
function literal_0(text) {
  _init_properties_SidebarDefinition_kt__ip7n37();
  return literal(new RichText(text));
}
function SidebarLine(text, value, showScore, scoreStyle, fallback) {
  this.xf_1 = text;
  this.yf_1 = value;
  this.zf_1 = showScore;
  this.ag_1 = scoreStyle;
  this.bg_1 = fallback;
}
var SidebarDefinition$Companion$instance;
var SidebarDefinition$static_init_state;
function SidebarDefinition$_get_modern__7glorl($this) {
  var tmp0 = $this.gg_1;
  var tmp = KProperty1;
  // Inline function 'kotlin.getValue' call
  getPropertyCallableRef('modern', 1, tmp, SidebarDefinition$SidebarDefinition$_get_modern_$ref_lkywit(), null);
  return tmp0.j1();
}
function SidebarDefinition$_get_basic__s34w0i($this) {
  var tmp0 = $this.hg_1;
  var tmp = KProperty1;
  // Inline function 'kotlin.getValue' call
  getPropertyCallableRef('basic', 1, tmp, SidebarDefinition$SidebarDefinition$_get_basic_$ref_lm2y3s(), null);
  return tmp0.j1();
}
function SidebarDefinition$prepare($this, customValues) {
  // Inline function 'kotlin.collections.mutableSetOf' call
  var warnings = LinkedHashSet$LinkedHashSet_init_$Create$();
  // Inline function 'kotlin.collections.mapIndexed' call
  var this_0 = $this.dg_1;
  // Inline function 'kotlin.collections.mapIndexedTo' call
  var destination = ArrayList$ArrayList_init_$Create$_0(collectionSizeOrDefault(this_0, 10));
  var index = 0;
  var _iterator__ex2g4s = this_0.f();
  while (_iterator__ex2g4s.g()) {
    var item = _iterator__ex2g4s.h();
    var _unary__edvuaz = index;
    index = _unary__edvuaz + 1 | 0;
    var index_0 = checkIndexOverflow(_unary__edvuaz);
    var score = get_lastIndex($this.dg_1) - index_0 | 0;
    var tmp0_elvis_lhs = item.zf_1;
    var show = tmp0_elvis_lhs == null ? $this.eg_1 : tmp0_elvis_lhs;
    var tmp1_elvis_lhs = item.ag_1;
    var style = tmp1_elvis_lhs == null ? $this.fg_1 : tmp1_elvis_lhs;
    var custom = !(item.yf_1 == null) && customValues;
    var fallback = !customValues && !(item.yf_1 == null);
    if (!customValues) {
      SidebarDefinition$reportFallback($this, warnings, fallback, show, style);
    }
    var numeric = custom || (customValues && !show) ? null : customValues && !(style == null) ? new RichText(score.toString(), style) : new RichText(score.toString());
    var tmp;
    if (fallback && !(item.bg_1 == null)) {
      tmp = new SidebarRowPlan(item.bg_1, null, score, numeric, false);
    } else {
      tmp = new SidebarRowPlan(item.xf_1, item.yf_1, score, numeric, custom);
    }
    var tmp$ret$3 = tmp;
    destination.e(tmp$ret$3);
  }
  var plans = destination;
  // Inline function 'kotlin.takeIf' call
  var tmp_0;
  // Inline function 'kotlin.collections.isNotEmpty' call
  if (!warnings.k()) {
    tmp_0 = warnings;
  } else {
    tmp_0 = null;
  }
  var tmp0_safe_receiver = tmp_0;
  return new SidebarLayout($this.cg_1, plans, customValues, tmp0_safe_receiver == null ? null : joinToString_0(tmp0_safe_receiver, ' '));
}
function SidebarDefinition$reportFallback($this, $receiver, inline, show, style) {
  if (inline) {
    $receiver.e('Custom values use inline text.');
  }
  if (inline || !show) {
    $receiver.e('Ordering scores remain visible.');
  }
  if (!inline && show && !(style == null)) {
    $receiver.e('This target cannot style Sidebar numbers.');
  }
}
function SidebarDefinition$Builder(legacy) {
  this.ig_1 = legacy;
  this.jg_1 = literal_0('');
  // Inline function 'kotlin.collections.mutableListOf' call
  this.kg_1 = ArrayList$ArrayList_init_$Create$();
  this.lg_1 = this.ig_1;
  this.mg_1 = null;
}
protoOf(SidebarDefinition$Builder).ng = function (text) {
  // Inline function 'kotlin.apply' call
  this.jg_1 = text;
  return this;
};
protoOf(SidebarDefinition$Builder).og = function (show) {
  // Inline function 'kotlin.apply' call
  this.lg_1 = show;
  return this;
};
protoOf(SidebarDefinition$Builder).pg = function (style) {
  // Inline function 'kotlin.apply' call
  this.mg_1 = style;
  return this;
};
protoOf(SidebarDefinition$Builder).qg = function (line) {
  // Inline function 'kotlin.apply' call
  this.kg_1.e(line);
  return this;
};
protoOf(SidebarDefinition$Builder).rg = function () {
  // Inline function 'kotlin.require' call
  if (!(this.kg_1.i() <= 15)) {
    var message = 'Sidebars support at most ' + 15 + ' lines. Lines provided: ' + this.kg_1.i() + '.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  return new SidebarDefinition(this.jg_1, this.ig_1 ? reversed(this.kg_1) : toList(this.kg_1), this.lg_1, this.mg_1);
};
function SidebarDefinition$Companion() {
  this.sg_1 = 15;
}
protoOf(SidebarDefinition$Companion).tg = function () {
  return new SidebarDefinition$Builder(false);
};
protoOf(SidebarDefinition$Companion).ug = function () {
  return new SidebarDefinition$Builder(true);
};
function SidebarDefinition$sam$dev_tarkan_titlemanager_engine_playback_Observer$0(function_0) {
  this.vg_1 = function_0;
}
protoOf(SidebarDefinition$sam$dev_tarkan_titlemanager_engine_playback_Observer$0).af = function (content) {
  return this.vg_1(content);
};
protoOf(SidebarDefinition$sam$dev_tarkan_titlemanager_engine_playback_Observer$0).v1 = function () {
  return this.vg_1;
};
protoOf(SidebarDefinition$sam$dev_tarkan_titlemanager_engine_playback_Observer$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, Observer)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(SidebarDefinition$sam$dev_tarkan_titlemanager_engine_playback_Observer$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function SidebarDefinition$SidebarDefinition$modern$delegate$lambda(this$0) {
  return function () {
    return SidebarDefinition$prepare(this$0, true);
  };
}
function SidebarDefinition$SidebarDefinition$_get_modern_$ref_lkywit() {
  return constructCallableReference(function (p0) {
    return SidebarDefinition$_get_modern__7glorl(p0);
  }, 1, 0, 4);
}
function SidebarDefinition$SidebarDefinition$basic$delegate$lambda(this$0) {
  return function () {
    return SidebarDefinition$prepare(this$0, false);
  };
}
function SidebarDefinition$SidebarDefinition$_get_basic_$ref_lm2y3s() {
  return constructCallableReference(function (p0) {
    return SidebarDefinition$_get_basic__s34w0i(p0);
  }, 1, 0, 5);
}
function SidebarDefinition$SidebarDefinition$frameAt$lambda($elapsedMillis, $inputs) {
  return function (it) {
    return it.sd($elapsedMillis, $inputs).kb_1;
  };
}
function SidebarDefinition$SidebarDefinition$watch$bind$lambda($fields, $field, $changed, $instance, $listener) {
  return function (it) {
    var tmp0 = $fields;
    // Inline function 'kotlin.collections.set' call
    var key = $field;
    tmp0.k3(key, it);
    $changed.e($field);
    $instance.zg($listener);
    return Unit$instance;
  };
}
function SidebarDefinition$getValue$ref(p0) {
  return constructCallableReference(function (p0_0) {
    var tmp0 = p0;
    return getValue(tmp0, p0_0);
  }, 1, 0, 6, 'getValue', [p0]);
}
function SidebarDefinition$SidebarDefinition$watch$lambda($layout, $previous, $changed, $fields) {
  return function () {
    var tmp = $previous._v;
    var state = $layout.eh(tmp, $changed, SidebarDefinition$getValue$ref($fields));
    $changed.e2();
    $previous._v = state;
    return state;
  };
}
function SidebarDefinition$watch$bind(fields, $playback, $recipient, instance, changed, $listener, field) {
  // Inline function 'kotlin.collections.contains' call
  // Inline function 'kotlin.collections.containsKey' call
  if ((isInterface(fields, KtMap) ? fields : THROW_CCE()).k1(field))
    return Unit$instance;
  var tmp = SidebarDefinition$SidebarDefinition$watch$bind$lambda(fields, field, changed, instance, $listener);
  var handle = $playback.cf($recipient, field, new SidebarDefinition$sam$dev_tarkan_titlemanager_engine_playback_Observer$0(tmp));
  instance.fh(handle);
}
function SidebarDefinition(heading, lines, showScores, scoreStyle) {
  this.cg_1 = heading;
  this.dg_1 = lines;
  this.eg_1 = showScores;
  this.fg_1 = scoreStyle;
  this.gg_1 = lazy(SidebarDefinition$SidebarDefinition$modern$delegate$lambda(this));
  this.hg_1 = lazy(SidebarDefinition$SidebarDefinition$basic$delegate$lambda(this));
}
protoOf(SidebarDefinition).gh = function (elapsedMillis, inputs, customValues) {
  // Inline function 'kotlin.require' call
  // Inline function 'kotlin.require' call
  if (!(compare(elapsedMillis, new Long(0, 0)) >= 0)) {
    var message = 'Failed requirement.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  return this.hh(customValues).ih(VOID, VOID, SidebarDefinition$SidebarDefinition$frameAt$lambda(elapsedMillis, inputs));
};
protoOf(SidebarDefinition).jh = function (playback, recipient, customValues, listener) {
  var layout = this.hh(customValues);
  // Inline function 'kotlin.collections.mutableMapOf' call
  var fields = LinkedHashMap$LinkedHashMap_init_$Create$();
  // Inline function 'kotlin.collections.mutableSetOf' call
  var changed = LinkedHashSet$LinkedHashSet_init_$Create$();
  var previous = {_v: null};
  var instance = new SidebarInstance(SidebarDefinition$SidebarDefinition$watch$lambda(layout, previous, changed, fields));
  try {
    SidebarDefinition$watch$bind(fields, playback, recipient, instance, changed, listener, layout.ah_1);
    var inductionVariable = 0;
    var last = layout.wf();
    if (inductionVariable < last)
      do {
        var index = inductionVariable;
        inductionVariable = inductionVariable + 1 | 0;
        var plan = layout.kh(index);
        SidebarDefinition$watch$bind(fields, playback, recipient, instance, changed, listener, plan.lh_1);
        var tmp0_safe_receiver = plan.mh_1;
        if (tmp0_safe_receiver == null)
          null;
        else {
          // Inline function 'kotlin.let' call
          SidebarDefinition$watch$bind(fields, playback, recipient, instance, changed, listener, tmp0_safe_receiver);
        }
      }
       while (inductionVariable < last);
  } catch ($p) {
    if ($p instanceof Error) {
      var failure = $p;
      instance.sb();
      throw failure;
    } else {
      throw $p;
    }
  }
  return instance;
};
protoOf(SidebarDefinition).hh = function (customValues) {
  return customValues ? SidebarDefinition$_get_modern__7glorl(this) : SidebarDefinition$_get_basic__s34w0i(this);
};
function SidebarLayout(heading, plans, customValues, warning) {
  this.ah_1 = heading;
  this.bh_1 = plans;
  this.ch_1 = customValues;
  this.dh_1 = warning;
}
protoOf(SidebarLayout).wf = function () {
  return this.bh_1.i();
};
protoOf(SidebarLayout).kh = function (index) {
  return this.bh_1.j(index);
};
protoOf(SidebarLayout).eh = function (previous, changed, read) {
  // Inline function 'kotlin.collections.buildList' call
  // Inline function 'kotlin.collections.buildListInternal' call
  // Inline function 'kotlin.apply' call
  var this_0 = ArrayList$ArrayList_init_$Create$();
  // Inline function 'kotlin.collections.forEachIndexed' call
  var index = 0;
  var _iterator__ex2g4s = this.bh_1.f();
  while (_iterator__ex2g4s.g()) {
    var item = _iterator__ex2g4s.h();
    var _unary__edvuaz = index;
    index = _unary__edvuaz + 1 | 0;
    var index_0 = checkIndexOverflow(_unary__edvuaz);
    if (previous == null || changed.p(item.lh_1) || contains(changed, item.mh_1)) {
      this_0.e(item.qh(read));
    } else {
      this_0.e(previous.rf_1.j(index_0));
    }
  }
  var rows = this_0.s3();
  return new SidebarState(read(this.ah_1), rows, this.ch_1, this.dh_1);
};
protoOf(SidebarLayout).ih = function (previous, changed, read, $super) {
  previous = previous === VOID ? null : previous;
  changed = changed === VOID ? emptySet() : changed;
  return $super === VOID ? this.eh(previous, changed, read) : $super.eh.call(this, previous, changed, read);
};
function SidebarRowPlan(text, value, score, numeric, custom) {
  this.lh_1 = text;
  this.mh_1 = value;
  this.nh_1 = score;
  this.oh_1 = numeric;
  this.ph_1 = custom;
}
protoOf(SidebarRowPlan).qh = function (read) {
  var label = read(this.lh_1);
  var tmp0_safe_receiver = this.mh_1;
  var tmp;
  if (tmp0_safe_receiver == null) {
    tmp = null;
  } else {
    // Inline function 'kotlin.let' call
    tmp = read(tmp0_safe_receiver);
  }
  var right = tmp;
  if (this.ph_1)
    return new SidebarRow(label, this.nh_1, right, true);
  var left = right == null || equals(right, get_empty()) ? label : label.equals(get_empty()) ? right : new RichText(VOID, VOID, listOf_0([label, get_space(), right]));
  return new SidebarRow(left, this.nh_1, this.oh_1, false);
};
function sam$dev_tarkan_titlemanager_engine_playback_Content$0(function_0) {
  this.rh_1 = function_0;
}
protoOf(sam$dev_tarkan_titlemanager_engine_playback_Content$0).sd = function (elapsedMillis, inputs) {
  return this.rh_1(elapsedMillis, inputs);
};
protoOf(sam$dev_tarkan_titlemanager_engine_playback_Content$0).v1 = function () {
  return this.rh_1;
};
protoOf(sam$dev_tarkan_titlemanager_engine_playback_Content$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, Content)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(sam$dev_tarkan_titlemanager_engine_playback_Content$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function literal$lambda($frame) {
  return function (_unused_var__etf5q3, _unused_var__etf5q3_0) {
    return $frame;
  };
}
var properties_initialized_SidebarDefinition_kt_wamgwx;
function _init_properties_SidebarDefinition_kt__ip7n37() {
  var state = properties_initialized_SidebarDefinition_kt_wamgwx;
  if (!state)
    return Unit$instance;
  if (state === 2)
    staticInitializationFailureWithClassName();
  properties_initialized_SidebarDefinition_kt_wamgwx = 0;
  try {
    empty_0 = new RichText();
    space = new RichText(' ');
  } catch ($p) {
    var reason = $p;
    properties_initialized_SidebarDefinition_kt_wamgwx = 2;
    staticInitializationFailure(reason);
  }
}
function SidebarListener() {
}
function SidebarInstance(sample) {
  this.wg_1 = sample;
  // Inline function 'kotlin.collections.mutableListOf' call
  this.xg_1 = ArrayList$ArrayList_init_$Create$();
  this.yg_1 = null;
}
protoOf(SidebarInstance).th = function () {
  var tmp0_elvis_lhs = this.yg_1;
  var tmp;
  if (tmp0_elvis_lhs == null) {
    var tmp0 = this.wg_1;
    var tmp$ret$0;
    $l$block: {
      // Inline function 'kotlin.checkNotNull' call
      if (tmp0 == null) {
        var message = 'Sidebar is closed.';
        throw IllegalStateException$IllegalStateException_init_$Create$_0(toString_1(message));
      } else {
        tmp$ret$0 = tmp0;
        break $l$block;
      }
    }
    // Inline function 'kotlin.also' call
    var this_0 = tmp$ret$0();
    this.yg_1 = this_0;
    tmp = this_0;
  } else {
    tmp = tmp0_elvis_lhs;
  }
  return tmp;
};
protoOf(SidebarInstance).fh = function (subscription) {
  this.xg_1.e(subscription);
};
protoOf(SidebarInstance).zg = function (listener) {
  if (this.yg_1 == null)
    return Unit$instance;
  this.yg_1 = null;
  listener.sh();
};
protoOf(SidebarInstance).sb = function () {
  this.wg_1 = null;
  this.yg_1 = null;
  // Inline function 'kotlin.collections.forEach' call
  var _iterator__ex2g4s = this.xg_1.f();
  while (_iterator__ex2g4s.g()) {
    var element = _iterator__ex2g4s.h();
    element.sb();
  }
  this.xg_1.e2();
};
var Sidebars$static_init_state;
function BrowserSidebar$sam$dev_tarkan_titlemanager_minecraft_hud_sidebar_SidebarListener$0(function_0) {
  this.uh_1 = function_0;
}
protoOf(BrowserSidebar$sam$dev_tarkan_titlemanager_minecraft_hud_sidebar_SidebarListener$0).sh = function () {
  return this.uh_1();
};
protoOf(BrowserSidebar$sam$dev_tarkan_titlemanager_minecraft_hud_sidebar_SidebarListener$0).v1 = function () {
  return this.uh_1;
};
protoOf(BrowserSidebar$sam$dev_tarkan_titlemanager_minecraft_hud_sidebar_SidebarListener$0).equals = function (other) {
  var tmp;
  if (!(other == null) && isInterface(other, SidebarListener)) {
    var tmp_0;
    if (!(other == null) && isInterface(other, FunctionAdapter)) {
      tmp_0 = equals(this.v1(), other.v1());
    } else {
      tmp_0 = false;
    }
    tmp = tmp_0;
  } else {
    tmp = false;
  }
  return tmp;
};
protoOf(BrowserSidebar$sam$dev_tarkan_titlemanager_minecraft_hud_sidebar_SidebarListener$0).hashCode = function () {
  return hashCode_0(this.v1());
};
function SidebarDefinition_0(heading, rows, legacy, showScores, scoreStyle) {
  legacy = legacy === VOID ? false : legacy;
  showScores = showScores === VOID ? legacy : showScores;
  scoreStyle = scoreStyle === VOID ? null : scoreStyle;
  var builder = legacy ? SidebarDefinition$Companion$instance.ug() : SidebarDefinition$Companion$instance.tg();
  builder.ng(heading.hf_1).og(showScores);
  if (!(scoreStyle == null)) {
    builder.pg(scoreStyle);
  }
  var inductionVariable = 0;
  var last = rows.length;
  while (inductionVariable < last) {
    var row = rows[inductionVariable];
    inductionVariable = inductionVariable + 1 | 0;
    var tmp = row.text.hf_1;
    var tmp0_safe_receiver = row.value;
    var tmp_0 = tmp0_safe_receiver == null ? null : tmp0_safe_receiver.hf_1;
    var tmp_1 = row.showScore;
    var tmp_2 = row.scoreStyle;
    var tmp1_safe_receiver = row.fallback;
    builder.qg(new SidebarLine(tmp, tmp_0, tmp_1, tmp_2, tmp1_safe_receiver == null ? null : tmp1_safe_receiver.hf_1));
  }
  this.vh_1 = builder.rg();
}
protoOf(SidebarDefinition_0).frameAt = function (elapsedMillis, inputs, customValues) {
  var tmp = ensureNotNull(Number.isSafeInteger(elapsedMillis));
  // Inline function 'kotlin.require' call
  if (!(typeof tmp === 'boolean' ? tmp : THROW_CCE())) {
    var message = 'Use safe integer milliseconds.';
    throw IllegalArgumentException$IllegalArgumentException_init_$Create$_0(toString_1(message));
  }
  return this.vh_1.gh(numberToLong(elapsedMillis), inputs, customValues);
};
protoOf(SidebarDefinition_0).watch = function (playback, recipient, customValues, changed) {
  var instance = this.vh_1.jh(playback.nf_1, recipient, customValues, new BrowserSidebar$sam$dev_tarkan_titlemanager_minecraft_hud_sidebar_SidebarListener$0(changed));
  return new SidebarInstance_0(instance);
};
function SidebarInstance_0(instance) {
  this.wh_1 = instance;
}
protoOf(SidebarInstance_0).th = function () {
  return this.wh_1.th();
};
protoOf(SidebarInstance_0).close = function () {
  return this.wh_1.sb();
};
//region block: post-declaration
protoOf(InternalHashMap).s4 = containsAllEntries;
defineProp(protoOf(RichStyle), 'color', protoOf(RichStyle).f9);
defineProp(protoOf(RichStyle), 'font', protoOf(RichStyle).o9);
defineProp(protoOf(RichStyle), 'bold', protoOf(RichStyle).p9);
defineProp(protoOf(RichStyle), 'italic', protoOf(RichStyle).q9);
defineProp(protoOf(RichStyle), 'underlined', protoOf(RichStyle).r9);
defineProp(protoOf(RichStyle), 'strikethrough', protoOf(RichStyle).s9);
defineProp(protoOf(RichStyle), 'obfuscated', protoOf(RichStyle).t9);
defineProp(protoOf(RichStyle), 'shadow', protoOf(RichStyle).u9);
defineProp(protoOf(InlineIcon), 'fallback', function () {
  return this.y9();
});
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).pb = startAt;
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_0).pb = startAt;
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_1).pb = startAt;
protoOf(sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0_2).pb = startAt;
protoOf(AnimationOwner$sam$dev_tarkan_titlemanager_engine_animation_PreparedAnimation$0).pb = startAt;
defineProp(protoOf(ReactivePlayback), 'nextWakeMillis', protoOf(ReactivePlayback).bf);
defineProp(protoOf(SidebarState), 'rowCount', protoOf(SidebarState).wf);
defineProp(protoOf(SidebarInstance_0), 'current', protoOf(SidebarInstance_0).th);
//endregion
//region block: init
Char$static_init_state = 1;
Long$static_init_state = 1;
properties_initialized_bitUtils_kt_i2bo3e = 1;
properties_initialized_reflectRuntime_kt_inkhwd = 1;
Unit$instance = new Unit();
ArrayList$static_init_state = 1;
InternalHashMap$Companion$instance = new InternalHashMap$Companion();
Regex$static_init_state = 1;
properties_initialized_stringJs_kt_nta8o4 = 1;
AbstractList$SubList$static_init_state = 1;
AbstractList$Companion$instance = new AbstractList$Companion();
AbstractMap$Companion$instance = new AbstractMap$Companion();
AbstractSet$Companion$instance = new AbstractSet$Companion();
EmptyIterator$instance = new EmptyIterator();
ReversedListReadOnly$static_init_state = 1;
IntRange$static_init_state = 1;
IntProgression$Companion$instance = new IntProgression$Companion();
UNINITIALIZED_VALUE$instance = new UNINITIALIZED_VALUE();
UInt$static_init_state = 1;
properties_initialized_RichStyle_kt_auy6m3 = 1;
properties_initialized_Graphemes_kt_8o6xbg = 1;
AnimationEngine$Companion$instance = new AnimationEngine$Companion();
AnimationEngine$static_init_state = 1;
properties_initialized_AnimationEngine_kt_rklel2 = 1;
EffectFrames$instance = new EffectFrames();
SupportLevel$static_init_state = 1;
SidebarDefinition$Companion$instance = new SidebarDefinition$Companion();
SidebarDefinition$static_init_state = 1;
properties_initialized_SidebarDefinition_kt_wamgwx = 1;
Sidebars$static_init_state = 1;
//endregion
//region block: eager init
MAX_VALUE = new Long(-1, 2147483647);
MIN_VALUE = new Long(0, -2147483648);
ToStringTable = makeToStringTable();
VOID = void 0;
//endregion
//region block: exports
RichStyle.empty = empty;
export {
  RichStyle as RichStyle,
  RichText as RichText,
  richText as richText,
  InlineIcon as InlineIcon,
  runs as runs,
  graphemes_0 as graphemes,
  styleGraphemes as styleGraphemes,
  Placeholder as Placeholder,
  placeholder as placeholder,
  constant as constant,
  Request as Request,
  Evaluation as Evaluation,
  Placeholders_0 as Placeholders,
  mapPlaceholder as mapPlaceholder,
  dependencies as dependencies,
  ExtensionPoint as ExtensionPoint,
  typewriter_0 as typewriter,
  marquee_0 as marquee,
  shine_0 as shine,
  gradient_0 as gradient,
  Animation as Animation,
  Playback as Playback,
  Frame as Frame,
  AnimationEngine_0 as AnimationEngine,
  AnimationOwner as AnimationOwner,
  Content_0 as Content,
  Subscription as Subscription,
  ReactivePlayback as ReactivePlayback,
  SidebarRow as SidebarRow,
  SidebarState as SidebarState,
  SidebarDefinition_0 as SidebarDefinition,
  SidebarInstance_0 as SidebarInstance,
};
//endregion

//# sourceMappingURL=TitleManager-minecraft-sidebar.mjs.map
