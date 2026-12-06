import { useState } from "react";

type BrandLogoProps = {
  className?: string;
};

export function BrandLogo({ className = "size-9" }: BrandLogoProps) {
  const [imgError, setImgError] = useState(false);

  if (imgError) {
    return (
      <div
        className={`flex shrink-0 items-center justify-center rounded-md bg-primary font-bold tracking-tight text-primary-foreground shadow-xs ${className}`}
        aria-label="Ferretería V&M"
      >
        <span className="text-xs">V&amp;M</span>
      </div>
    );
  }

  return (
    <img
      src="/logo-vm.png"
      alt="Ferretería V&M"
      onError={() => setImgError(true)}
      className={`shrink-0 rounded-md object-contain bg-white/95 p-0.5 ${className}`}
    />
  );
}
