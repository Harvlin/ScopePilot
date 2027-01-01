import { SkeletonList } from "@/components/ui/states";

export default function Loading() {
  return (
    <div className="mx-auto w-full max-w-[1200px] px-gutter py-s7">
      <SkeletonList rows={4} />
    </div>
  );
}
