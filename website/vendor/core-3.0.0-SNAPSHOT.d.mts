type Nullable<T> = T | null | undefined
declare function KtSingleton<T>(): T & (abstract new() => any);
export declare function parseHexColorRgb(color: string): number;
export declare function parseColorRgb(color: string): number;
export declare function parseColor(color: string): OklchColor;
export declare class GradientSampler {
    constructor(colors: Array<string>, colorSpace: string);
    sampleRgb(position: number): number;
}
export declare namespace GradientSampler {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => GradientSampler;
    }
}
export declare class OklchColor {
    constructor(lightness: number, chroma: number, hue: number);
    get lightness(): number;
    get chroma(): number;
    get hue(): number;
    get rgb(): number;
}
export declare namespace OklchColor {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => OklchColor;
    }
}
export declare class Gradient {
    constructor(colors: Array<string>, colorSpace: string);
    sampleRgb(position: number): number;
}
export declare namespace Gradient {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => Gradient;
    }
}
export declare function typewriter(content: RichText, stepMillis: number): Animation;
export declare function marquee(content: RichText, stepMillis: number, width: number): Animation;
export declare function shine(content: RichText, stepMillis: number, base: RichStyle, highlight: RichStyle): Animation;
export declare function gradient(content: RichText, stepMillis: number, colors: Array<string>): Animation;
export declare class Animation {
    private constructor();
    prepare(): Animation;
    frameAt(elapsedMillis: number): Frame;
    startAt(startMillis: number): Playback;
}
export declare namespace Animation {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => Animation;
    }
}
export declare class Playback {
    private constructor();
    frameAt(nowMillis: number): Frame;
    close(): void;
}
export declare namespace Playback {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => Playback;
    }
}
export declare class Frame {
    constructor(content: RichText, remainingMillis: Nullable<number>);
    get content(): RichText;
    get remainingMillis(): Nullable<number>;
}
export declare namespace Frame {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => Frame;
    }
}
export declare class AnimationEngine {
    constructor();
    owner(): AnimationOwner;
    define(name: string, content: RichText, stepMillis: number): Animation;
    find<T extends any>(point: ExtensionPoint<T>, name: string): Nullable<T>;
    close(): void;
}
export declare namespace AnimationEngine {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => AnimationEngine;
    }
}
export declare class AnimationOwner {
    private constructor();
    effect(id: string, prepare: (p0: RichText, p1: number) => (p0: number) => Frame, aliases?: Array<string>): void;
    register<T extends any>(point: ExtensionPoint<T>, id: string, provider: T, aliases?: Array<string>): void;
    close(): void;
}
export declare namespace AnimationOwner {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => AnimationOwner;
    }
}
export declare class ExtensionPoint<T extends any> {
    constructor();
}
export declare namespace ExtensionPoint {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new <T extends any>() => ExtensionPoint<T>;
    }
}
export declare abstract class TextMode {
    private constructor();
    static get LEGACY(): TextMode & {
        get name(): "LEGACY";
        get ordinal(): 0;
    };
    static get MIXED(): TextMode & {
        get name(): "MIXED";
        get ordinal(): 1;
    };
    static get MINIMESSAGE(): TextMode & {
        get name(): "MINIMESSAGE";
        get ordinal(): 2;
    };
    static values(): [typeof TextMode.LEGACY, typeof TextMode.MIXED, typeof TextMode.MINIMESSAGE];
    static valueOf(value: string): TextMode;
    get name(): "LEGACY" | "MIXED" | "MINIMESSAGE";
    get ordinal(): 0 | 1 | 2;
}
export declare namespace TextMode {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TextMode;
    }
}
export declare abstract class MinecraftText {
    static readonly getInstance: () => typeof MinecraftText.$metadata$.type;
    private constructor();
}
export declare namespace MinecraftText {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        abstract class type extends KtSingleton<constructor>() {
            private constructor();
        }
        abstract class constructor {
            parse(source: string, mode?: TextMode, values?: Array<RichText>): RichText;
            private constructor();
        }
    }
}
export declare interface InlineObject extends InlineElement {
    readonly fallback: Nullable<string>;
    readonly __doNotUseOrImplementIt: {
        readonly "dev.tarkan.titlemanager.text.InlineObject": unique symbol;
    } & InlineElement["__doNotUseOrImplementIt"];
}
export declare namespace InlineObject {
    class NamedIcon implements InlineObject {
        constructor(name: string);
        copy(name?: string): InlineObject.NamedIcon;
        equals(other: Nullable<any>): boolean;
        hashCode(): number;
        toString(): string;
        get name(): string;
        get fallback(): Nullable<string>;
        readonly __doNotUseOrImplementIt: InlineObject["__doNotUseOrImplementIt"] & InlineElement["__doNotUseOrImplementIt"];
    }
    namespace NamedIcon {
        /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
        namespace $metadata$ {
            const constructor: abstract new () => NamedIcon;
        }
    }
    class PlayerHead implements InlineObject {
        constructor(source: string, hat?: boolean, fallback?: Nullable<string>);
        copy(source?: string, hat?: boolean, fallback?: Nullable<string>): InlineObject.PlayerHead;
        equals(other: Nullable<any>): boolean;
        hashCode(): number;
        toString(): string;
        get source(): string;
        get hat(): boolean;
        get fallback(): Nullable<string>;
        readonly __doNotUseOrImplementIt: InlineObject["__doNotUseOrImplementIt"] & InlineElement["__doNotUseOrImplementIt"];
    }
    namespace PlayerHead {
        /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
        namespace $metadata$ {
            const constructor: abstract new () => PlayerHead;
        }
    }
    class Sprite implements InlineObject {
        constructor(source: string, atlas?: Nullable<string>, fallback?: Nullable<string>);
        copy(source?: string, atlas?: Nullable<string>, fallback?: Nullable<string>): InlineObject.Sprite;
        equals(other: Nullable<any>): boolean;
        hashCode(): number;
        toString(): string;
        get source(): string;
        get atlas(): Nullable<string>;
        get fallback(): Nullable<string>;
        readonly __doNotUseOrImplementIt: InlineObject["__doNotUseOrImplementIt"] & InlineElement["__doNotUseOrImplementIt"];
    }
    namespace Sprite {
        /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
        namespace $metadata$ {
            const constructor: abstract new () => Sprite;
        }
    }
}
export declare function placeholder(name: string, argument?: Nullable<string>): Placeholder<any>;
export declare function constant<T extends any>(value: T): Placeholder<T>;
export declare class Placeholder<T extends any> {
    private constructor();
    orElse(fallback: T): Placeholder<T>;
}
export declare namespace Placeholder {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new <T extends any>() => Placeholder<T>;
    }
}
export declare class Request {
    constructor(name: string, argument: Nullable<string>);
    copy(name?: string, argument?: Nullable<string>): Request;
    equals(other: Nullable<any>): boolean;
    hashCode(): number;
    toString(): string;
    get name(): string;
    get argument(): Nullable<string>;
}
export declare namespace Request {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => Request;
    }
}
export declare class Evaluation {
    private constructor();
    value<T extends any>(expression: Placeholder<T>): Nullable<T>;
    display<T extends any>(expression: Placeholder<T>): Nullable<RichText>;
}
export declare namespace Evaluation {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => Evaluation;
    }
}
export declare function mapPlaceholder<T extends any, R extends any>(expression: Placeholder<T>, transform: (p0: T) => Nullable<R>): Placeholder<R>;
export declare function dependencies(frame: Evaluation): Array<Request>;
export declare class Placeholders<C extends any> {
    constructor();
    provider(name: string, provide: (p0: C, p1: Nullable<string>) => Nullable<any>): Placeholders<C>;
    alias<T extends any>(name: string, expression: Placeholder<T>): Placeholders<C>;
    evaluate(recipient: C, inputs?: Array<Input>): Evaluation;
}
export declare namespace Placeholders {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new <C extends any>() => Placeholders<C>;
    }
}
export declare interface Input {
    readonly name: string;
    readonly value: any;
}
export declare function richText(text?: string, style?: RichStyle, children?: Array<RichText>, element?: Nullable<InlineElement>): RichText;
export declare interface InlineElement {
    readonly fallback: Nullable<string>;
    readonly __doNotUseOrImplementIt: {
        readonly "dev.tarkan.titlemanager.engine.text.InlineElement": unique symbol;
    };
}
export declare class RichText {
    private constructor();
    plainText(): string;
    truncate(count: number): RichText;
    equals(other: Nullable<any>): boolean;
    hashCode(): number;
    get text(): string;
    get style(): RichStyle;
    get element(): Nullable<InlineElement>;
}
export declare namespace RichText {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => RichText;
    }
}
export declare function runs(content: RichText): Array<RichText>;
export declare function graphemes(content: RichText): Array<RichText>;
export declare function styleGraphemes(content: RichText, transform: (p0: number, p1: RichStyle) => RichStyle): RichText;
export declare class InlineIcon<T> implements InlineElement {
    constructor(value: T, fallback?: Nullable<string>);
    get value(): T;
    get fallback(): Nullable<string>;
    readonly __doNotUseOrImplementIt: InlineElement["__doNotUseOrImplementIt"];
}
export declare namespace InlineIcon {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new <T>() => InlineIcon<T>;
    }
}
export declare class RichStyle {
    private constructor();
    static empty(): RichStyle;
    withColor(value: Nullable<string>): RichStyle;
    withFont(value: Nullable<string>): RichStyle;
    withBold(value: Nullable<boolean>): RichStyle;
    withItalic(value: Nullable<boolean>): RichStyle;
    withUnderlined(value: Nullable<boolean>): RichStyle;
    withStrikethrough(value: Nullable<boolean>): RichStyle;
    withObfuscated(value: Nullable<boolean>): RichStyle;
    withShadow(value: Nullable<number>): RichStyle;
    equals(other: Nullable<any>): boolean;
    hashCode(): number;
    get color(): Nullable<string>;
    get font(): Nullable<string>;
    get bold(): Nullable<boolean>;
    get italic(): Nullable<boolean>;
    get underlined(): Nullable<boolean>;
    get strikethrough(): Nullable<boolean>;
    get obfuscated(): Nullable<boolean>;
    get shadow(): Nullable<number>;
}
export declare namespace RichStyle {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => RichStyle;
    }
}
export declare class MinecraftAnimations {
    constructor(mode: TextMode, engine?: AnimationEngine, maxEffectFrames?: number);
    gradient(name: string, colors: NamedGradient, precision: number): void;
    file(name: string, source: string, qualified?: boolean): void;
    compile(source: string, loop: boolean, inputs?: Nullable<Evaluation>, qualified?: boolean): Animation;
}
export declare namespace MinecraftAnimations {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => MinecraftAnimations;
    }
}
export declare class NamedGradient {
    constructor(colors: Array<string>, colorSpace: string);
    sampleColors(precision: number, mirrored: boolean): Array<string>;
    clampedPrecision(text: string): number;
    renderFrame(text: string, separator: string, colors: Array<string>, frame: number): string;
}
export declare namespace NamedGradient {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => NamedGradient;
    }
}
export declare class TitleManagerParseResult {
    constructor(lines: Array<TitleManagerParsedLine>, errors: Array<TitleManagerParseError>);
    get lines(): Array<TitleManagerParsedLine>;
    get errors(): Array<TitleManagerParseError>;
    get isSuccess(): boolean;
}
export declare namespace TitleManagerParseResult {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TitleManagerParseResult;
    }
}
export declare class TitleManagerParsedLine {
    constructor(lineNumber: number, fadeInMilliseconds: number, stayMilliseconds: number, fadeOutMilliseconds: number, totalMilliseconds: number, text: string, nodes: Array<TitleManagerParsedNode>);
    get lineNumber(): number;
    get fadeInMilliseconds(): number;
    get stayMilliseconds(): number;
    get fadeOutMilliseconds(): number;
    get totalMilliseconds(): number;
    get text(): string;
    get nodes(): Array<TitleManagerParsedNode>;
}
export declare namespace TitleManagerParsedLine {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TitleManagerParsedLine;
    }
}
export declare class TitleManagerParsedNode {
    constructor(type: string, text: string, id: string, data: Nullable<string>);
    get type(): string;
    get text(): string;
    get id(): string;
    get data(): Nullable<string>;
}
export declare namespace TitleManagerParsedNode {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TitleManagerParsedNode;
    }
}
export declare class TitleManagerParseError {
    constructor(lineNumber: number, line: string, message: string);
    get lineNumber(): number;
    get line(): string;
    get message(): string;
}
export declare namespace TitleManagerParseError {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TitleManagerParseError;
    }
}
export declare class TitleManagerTimelineResult {
    constructor(frames: Array<TitleManagerTimelineFrame>, errors: Array<TitleManagerParseError>, isInfinite: boolean, totalMilliseconds: Nullable<number>);
    frameAt(milliseconds: number): Nullable<TitleManagerTimelineFrame>;
    get frames(): Array<TitleManagerTimelineFrame>;
    get errors(): Array<TitleManagerParseError>;
    get isInfinite(): boolean;
    get totalMilliseconds(): Nullable<number>;
    get isSuccess(): boolean;
}
export declare namespace TitleManagerTimelineResult {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TitleManagerTimelineResult;
    }
}
export declare class TitleManagerTimelineFrame {
    constructor(frameNumber: number, startMilliseconds: number, endMilliseconds: Nullable<number>, fadeInMilliseconds: number, stayMilliseconds: number, fadeOutMilliseconds: number, totalMilliseconds: number, text: string);
    get frameNumber(): number;
    get startMilliseconds(): number;
    get endMilliseconds(): Nullable<number>;
    get fadeInMilliseconds(): number;
    get stayMilliseconds(): number;
    get fadeOutMilliseconds(): number;
    get totalMilliseconds(): number;
    get text(): string;
}
export declare namespace TitleManagerTimelineFrame {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TitleManagerTimelineFrame;
    }
}
export declare class TitleManagerLegacyTextSegment {
    constructor(text: string, color: Nullable<string>, bold: boolean, italic: boolean, underlined: boolean, strikethrough: boolean, obfuscated: boolean);
    get text(): string;
    get color(): Nullable<string>;
    get bold(): boolean;
    get italic(): boolean;
    get underlined(): boolean;
    get strikethrough(): boolean;
    get obfuscated(): boolean;
}
export declare namespace TitleManagerLegacyTextSegment {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        const constructor: abstract new () => TitleManagerLegacyTextSegment;
    }
}
export declare abstract class TitleManagerCoreApi {
    static readonly getInstance: () => typeof TitleManagerCoreApi.$metadata$.type;
    private constructor();
}
export declare namespace TitleManagerCoreApi {
    /** @deprecated $metadata$ is used for internal purposes, please don't use it in your code, because it can be removed at any moment */
    namespace $metadata$ {
        abstract class type extends KtSingleton<constructor>() {
            private constructor();
        }
        abstract class constructor {
            parseAnimationText(text: string): TitleManagerParseResult;
            parseAnimationTextWithTimingScale(text: string, timingScale: number): TitleManagerParseResult;
            parseQualifiedAnimationText(text: string, timingScale: number): TitleManagerParseResult;
            createAnimationTimeline(text: string): TitleManagerTimelineResult;
            createAnimationTimelineWithTimingScale(text: string, timingScale: number): TitleManagerTimelineResult;
            createAnimationTimelineWithSafetyLimits(text: string, timingScale: number, maxInputCharacters: number, maxLines: number, maxFrames: number, maxOutputCharacters: number): TitleManagerTimelineResult;
            renderLegacyText(text: string): Array<TitleManagerLegacyTextSegment>;
            translateLegacyColorCodes(text: string): string;
            parseColor(color: string): OklchColor;
            parseColorRgb(color: string): number;
            createGradient(colors: Array<string>, colorSpace: string): GradientSampler;
            legacyColorCode(color: string): string;
            legacyRgbColorCode(red: number, green: number, blue: number): string;
            legacyRgbIntColorCode(rgb: number): string;
            parseLegacyHexColorRgb(color: string): number;
            formatLegacyGradient(data: Nullable<string>): string;
            splitTypedLineBreak(text: string, limit: number): Array<string>;
            private constructor();
        }
    }
}