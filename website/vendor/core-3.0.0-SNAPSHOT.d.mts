type Nullable<T> = T | null | undefined
declare function KtSingleton<T>(): T & (abstract new() => any);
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
export declare class GradientSampler {
    private constructor();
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