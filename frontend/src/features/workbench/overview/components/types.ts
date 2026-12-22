import type {ParserInfo} from "@/lib/api/types.ts";

export type ParserInfoErrorItemsProps = {
    info: ParserInfo,
    parseErrorItems: string[]
}

export type ParserInfoProps = {
    info: ParserInfo
}