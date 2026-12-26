{
  description = "Bloody Remote host and Blood development shell";

  inputs = {
    nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";
    blood-nix = {
      url = "github:grisetio/blood-nix/40f6e6e652f96ac43daf1692b8e2359e31df7a5c";
      inputs.nixpkgs.follows = "nixpkgs";
    };
  };

  outputs = {self, nixpkgs, blood-nix}: let
    forAllSystems = nixpkgs.lib.genAttrs (builtins.attrNames blood-nix.packages);
  in {
    packages = forAllSystems (system: let
      pkgs = nixpkgs.legacyPackages.${system};
      # The Linux backend opens desktop libraries dynamically, including on NixOS.
      desktop = with pkgs; [libx11 libxtst libxfixes gtk3 glib libayatana-appindicator];
      helpers = with pkgs; [grim wl-clipboard wtype xclip];
      server = blood-nix.lib.${system}.buildBloodPackage {
        pname = "bloody-remote-server";
        version = "1.2.0";
        src = ./server;
        entry = "pc_remote.main";
        doLint = true;
        nativeBuildInputs = [pkgs.makeWrapper];
        # The HTTP routes read web/ and assets/ relative to the working directory.
        postInstall = ''
          data="$out/share/bloody-remote"
          mkdir -p "$data"
          cp -r web assets "$data/"
          wrapProgram "$out/bin/bloody-remote-server" --chdir "$data" \
            ${pkgs.lib.optionalString pkgs.stdenv.isLinux ''
              --prefix LD_LIBRARY_PATH : "${pkgs.lib.makeLibraryPath desktop}" \
              --suffix PATH : "${pkgs.lib.makeBinPath helpers}"
            ''}
        '';
      };
    in {
      default = server;
      bloody-remote-server = server;
    });

    checks = forAllSystems (system: {
      inherit (self.packages.${system}) default;
    });

    devShells = forAllSystems (system: {
      default = blood-nix.lib.${system}.mkDevShell {src = ./server;};
    });
  };
}
