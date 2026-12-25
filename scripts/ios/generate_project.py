import hashlib
import os
from pathlib import Path

# Unabhängig vom aktuellen Arbeitsverzeichnis immer auf <repo-root>/ios arbeiten.
SCRIPT_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent.parent
IOS_DIR = REPO_ROOT / "ios"
if not IOS_DIR.is_dir():
    raise RuntimeError(f"iOS-Verzeichnis nicht gefunden: {IOS_DIR}")
os.chdir(IOS_DIR)


def make_id(val: str) -> str:
    return hashlib.md5(val.encode("utf-8")).hexdigest()[:24].upper()


app_files = [
    "App/TrainSammlerApp.swift",
    "Models/Enums.swift",
    "Models/SharedResourceLoader.swift",
    "Models/TrainCatalogMetadata.swift",
    "Models/TrainModel.swift",
    "Models/TrainModel+Identification.swift",
    "Models/SpottedTrain.swift",
    "Models/BingoGame.swift",
    "Models/BingoItem.swift",
    "Services/LocationManager.swift",
    "Services/DataSeeder.swift",
    "Services/SpottingService.swift",
    "Services/ImageCompressor.swift",
    "Services/BackupService.swift",
    "ViewModels/QuickSpotViewModel.swift",
    "ViewModels/StatsViewModel.swift",
    "ViewModels/BingoViewModel.swift",
    "Views/ContentView.swift",
    "Views/QuickSpotView.swift",
    "Views/TrainCatalogView.swift",
    "Views/TrainDetailView.swift",
    "Views/DBBingoView.swift",
    "Views/BingoHistorySheet.swift",
    "Views/PhotoPreviewSheet.swift",
    "Views/SpottedHistoryView.swift",
    "Views/StatsView.swift",
    "Views/SettingsView.swift",
    "Views/DesignSystem/AppTheme.swift",
    "Views/DesignSystem/DesignComponents.swift",
    "Views/DesignSystem/TicketCardView.swift",
    "Views/Components/RarityBadgeView.swift",
    "Views/Components/TrainImageView.swift",
    "Views/Components/CameraPickerView.swift",
    "Views/Components/ShareCardRenderer.swift",
    "Assets.xcassets",
    "Info.plist",
]

test_dir = "trainSammlerTests"
test_files = []
if os.path.isdir(test_dir):
    for root, _, filenames in os.walk(test_dir):
        for fn in sorted(filenames):
            if fn.endswith(".swift"):
                rel = os.path.relpath(os.path.join(root, fn), ".").replace(os.sep, "/")
                test_files.append(rel)
    test_files.sort()

# Shared-Verzeichnisse als Folder-References ausschließlich ins Test-Target einbinden
# (niemals in das App-Bundle!). Erhält Unterordner und funktioniert auch in Sandbox/CI.
test_resource_folders = [
    "../shared/fixtures",
    "../shared/catalog",
    "../shared/bingo",
    "../shared/rules",
    "../shared/design",
    "../shared/schemas",
]
for rel_folder in test_resource_folders:
    if not os.path.isdir(rel_folder):
        raise RuntimeError(f"Shared-Testordner nicht gefunden: {rel_folder}")

project_name = "trainSammler"
target_name = "trainSammler"
test_target_name = "trainSammlerTests"
marketing_version = "2.1"
current_project_version = "1"

proj_id = make_id("PROJECT")
main_group_id = make_id("MAIN_GROUP")
products_group_id = make_id("PRODUCTS_GROUP")
tests_group_id = make_id("TESTS_GROUP")

target_id = make_id("TARGET")
product_file_id = make_id("PRODUCT_APP")
sources_build_phase_id = make_id("SOURCES_PHASE")
frameworks_build_phase_id = make_id("FRAMEWORKS_PHASE")
resources_build_phase_id = make_id("RESOURCES_PHASE")

test_target_id = make_id("TEST_TARGET")
test_product_file_id = make_id("PRODUCT_TESTS")
test_sources_build_phase_id = make_id("TEST_SOURCES_PHASE")
test_frameworks_build_phase_id = make_id("TEST_FRAMEWORKS_PHASE")
test_resources_build_phase_id = make_id("TEST_RESOURCES_PHASE")
test_dep_id = make_id("TEST_TARGET_DEP")
test_container_proxy_id = make_id("TEST_CONTAINER_PROXY")

proj_conf_list_id = make_id("PROJ_CONF_LIST")
proj_conf_debug_id = make_id("PROJ_CONF_DEBUG")
proj_conf_release_id = make_id("PROJ_CONF_RELEASE")

target_conf_list_id = make_id("TARGET_CONF_LIST")
target_conf_debug_id = make_id("TARGET_CONF_DEBUG")
target_conf_release_id = make_id("TARGET_CONF_RELEASE")

test_conf_list_id = make_id("TEST_CONF_LIST")
test_conf_debug_id = make_id("TEST_CONF_DEBUG")
test_conf_release_id = make_id("TEST_CONF_RELEASE")


def build_entries(paths, prefix=""):
    entries = []
    for f in paths:
        f_ref_id = make_id(f"{prefix}REF_{f}")
        b_file_id = make_id(f"{prefix}BUILD_{f}")
        filename = os.path.basename(f)
        is_resource = f.endswith(".xcassets") or os.path.isdir(f)
        is_source = f.endswith(".swift")
        if f.endswith(".xcassets"):
            file_type = "folder.assetcatalog"
        elif os.path.isdir(f):
            file_type = "folder"
        elif is_source:
            file_type = "sourcecode.swift"
        elif f.endswith(".plist"):
            file_type = "text.plist.xml"
        else:
            file_type = "text"
        entries.append(
            {
                "path": f,
                "filename": filename,
                "ref_id": f_ref_id,
                "build_id": b_file_id,
                "is_resource": is_resource,
                "is_source": is_source,
                "file_type": file_type,
            }
        )
    return entries


file_entries = build_entries(app_files)
test_entries = build_entries(test_files, prefix="TEST_")
test_resource_entries = build_entries(test_resource_folders, prefix="TEST_RES_")

pbx = []
pbx.append("// !$*UTF8*$!")
pbx.append("{")
pbx.append("\tarchiveVersion = 1;")
pbx.append("\tclasses = {")
pbx.append("\t};")
pbx.append("\tobjectVersion = 56;")
pbx.append("\tobjects = {")

# PBXBuildFile
pbx.append("\n/* Begin PBXBuildFile section */")
for item in file_entries:
    if item["is_resource"]:
        pbx.append(
            f"\t\t{item['build_id']} /* {item['filename']} in Resources */ = {{isa = PBXBuildFile; fileRef = {item['ref_id']} /* {item['filename']} */; }};"
        )
    elif item["is_source"]:
        pbx.append(
            f"\t\t{item['build_id']} /* {item['filename']} in Sources */ = {{isa = PBXBuildFile; fileRef = {item['ref_id']} /* {item['filename']} */; }};"
        )
for item in test_entries:
    if item["is_source"]:
        pbx.append(
            f"\t\t{item['build_id']} /* {item['filename']} in Sources */ = {{isa = PBXBuildFile; fileRef = {item['ref_id']} /* {item['filename']} */; }};"
        )
for item in test_resource_entries:
    if item["is_resource"]:
        pbx.append(
            f"\t\t{item['build_id']} /* {item['filename']} in Resources */ = {{isa = PBXBuildFile; fileRef = {item['ref_id']} /* {item['filename']} */; }};"
        )
pbx.append("/* End PBXBuildFile section */")

# PBXContainerItemProxy
pbx.append("\n/* Begin PBXContainerItemProxy section */")
pbx.append(f"\t\t{test_container_proxy_id} /* PBXContainerItemProxy */ = {{")
pbx.append("\t\t\tisa = PBXContainerItemProxy;")
pbx.append(f"\t\t\tcontainerPortal = {proj_id} /* Project object */;")
pbx.append("\t\t\tproxyType = 1;")
pbx.append(f"\t\t\tremoteGlobalIDString = {target_id};")
pbx.append(f"\t\t\tremoteInfo = {target_name};")
pbx.append("\t\t};")
pbx.append("/* End PBXContainerItemProxy section */")

# PBXFileReference
pbx.append("\n/* Begin PBXFileReference section */")
pbx.append(
    f"\t\t{product_file_id} /* {target_name}.app */ = {{isa = PBXFileReference; explicitFileType = wrapper.application; includeInIndex = 0; path = {target_name}.app; sourceTree = BUILT_PRODUCTS_DIR; }};"
)
pbx.append(
    f"\t\t{test_product_file_id} /* {test_target_name}.xctest */ = {{isa = PBXFileReference; explicitFileType = wrapper.cfbundle; includeInIndex = 0; path = {test_target_name}.xctest; sourceTree = BUILT_PRODUCTS_DIR; }};"
)
for item in file_entries + test_entries + test_resource_entries:
    pbx.append(
        f"\t\t{item['ref_id']} /* {item['filename']} */ = {{isa = PBXFileReference; lastKnownFileType = {item['file_type']}; path = \"{item['path']}\"; sourceTree = \"<group>\"; }};"
    )
pbx.append("/* End PBXFileReference section */")

# PBXFrameworksBuildPhase
pbx.append("\n/* Begin PBXFrameworksBuildPhase section */")
for phase_id in (frameworks_build_phase_id, test_frameworks_build_phase_id):
    pbx.append(f"\t\t{phase_id} /* Frameworks */ = {{")
    pbx.append("\t\t\tisa = PBXFrameworksBuildPhase;")
    pbx.append("\t\t\tbuildActionMask = 2147483647;")
    pbx.append("\t\t\tfiles = (")
    pbx.append("\t\t\t);")
    pbx.append("\t\t\trunOnlyForDeploymentPostprocessing = 0;")
    pbx.append("\t\t};")
pbx.append("/* End PBXFrameworksBuildPhase section */")

# PBXGroup
pbx.append("\n/* Begin PBXGroup section */")
pbx.append(f"\t\t{main_group_id} = {{")
pbx.append("\t\t\tisa = PBXGroup;")
pbx.append("\t\t\tchildren = (")
for item in file_entries:
    pbx.append(f"\t\t\t\t{item['ref_id']} /* {item['filename']} */,")
pbx.append(f"\t\t\t\t{tests_group_id} /* {test_target_name} */,")
pbx.append(f"\t\t\t\t{products_group_id} /* Products */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\tsourceTree = \"<group>\";")
pbx.append("\t\t};")

pbx.append(f"\t\t{tests_group_id} /* {test_target_name} */ = {{")
pbx.append("\t\t\tisa = PBXGroup;")
pbx.append("\t\t\tchildren = (")
for item in test_entries + test_resource_entries:
    pbx.append(f"\t\t\t\t{item['ref_id']} /* {item['filename']} */,")
pbx.append("\t\t\t);")
pbx.append(f"\t\t\tname = {test_target_name};")
pbx.append("\t\t\tsourceTree = \"<group>\";")
pbx.append("\t\t};")

pbx.append(f"\t\t{products_group_id} /* Products */ = {{")
pbx.append("\t\t\tisa = PBXGroup;")
pbx.append("\t\t\tchildren = (")
pbx.append(f"\t\t\t\t{product_file_id} /* {target_name}.app */,")
pbx.append(f"\t\t\t\t{test_product_file_id} /* {test_target_name}.xctest */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\tname = Products;")
pbx.append("\t\t\tsourceTree = \"<group>\";")
pbx.append("\t\t};")
pbx.append("/* End PBXGroup section */")

# PBXNativeTarget
pbx.append("\n/* Begin PBXNativeTarget section */")
pbx.append(f"\t\t{target_id} /* {target_name} */ = {{")
pbx.append("\t\t\tisa = PBXNativeTarget;")
pbx.append(
    f"\t\t\tbuildConfigurationList = {target_conf_list_id} /* Build configuration list for PBXNativeTarget \"{target_name}\" */;"
)
pbx.append("\t\t\tbuildPhases = (")
pbx.append(f"\t\t\t\t{sources_build_phase_id} /* Sources */,")
pbx.append(f"\t\t\t\t{frameworks_build_phase_id} /* Frameworks */,")
pbx.append(f"\t\t\t\t{resources_build_phase_id} /* Resources */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\tbuildRules = (")
pbx.append("\t\t\t);")
pbx.append("\t\t\tdependencies = (")
pbx.append("\t\t\t);")
pbx.append(f"\t\t\tname = {target_name};")
pbx.append(f"\t\t\tproductName = {target_name};")
pbx.append(f"\t\t\tproductReference = {product_file_id} /* {target_name}.app */;")
pbx.append("\t\t\tproductType = \"com.apple.product-type.application\";")
pbx.append("\t\t};")

pbx.append(f"\t\t{test_target_id} /* {test_target_name} */ = {{")
pbx.append("\t\t\tisa = PBXNativeTarget;")
pbx.append(
    f"\t\t\tbuildConfigurationList = {test_conf_list_id} /* Build configuration list for PBXNativeTarget \"{test_target_name}\" */;"
)
pbx.append("\t\t\tbuildPhases = (")
pbx.append(f"\t\t\t\t{test_sources_build_phase_id} /* Sources */,")
pbx.append(f"\t\t\t\t{test_frameworks_build_phase_id} /* Frameworks */,")
pbx.append(f"\t\t\t\t{test_resources_build_phase_id} /* Resources */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\tbuildRules = (")
pbx.append("\t\t\t);")
pbx.append("\t\t\tdependencies = (")
pbx.append(f"\t\t\t\t{test_dep_id} /* PBXTargetDependency */,")
pbx.append("\t\t\t);")
pbx.append(f"\t\t\tname = {test_target_name};")
pbx.append(f"\t\t\tproductName = {test_target_name};")
pbx.append(f"\t\t\tproductReference = {test_product_file_id} /* {test_target_name}.xctest */;")
pbx.append("\t\t\tproductType = \"com.apple.product-type.bundle.unit-test\";")
pbx.append("\t\t};")
pbx.append("/* End PBXNativeTarget section */")

# PBXProject
pbx.append("\n/* Begin PBXProject section */")
pbx.append(f"\t\t{proj_id} /* Project object */ = {{")
pbx.append("\t\t\tisa = PBXProject;")
pbx.append("\t\t\tattributes = {")
pbx.append("\t\t\t\tBuildIndependentTargetsInParallel = 1;")
pbx.append("\t\t\t\tLastUpgradeCheck = 2700;")
pbx.append("\t\t\t\tTargetAttributes = {")
pbx.append(f"\t\t\t\t\t{test_target_id} = {{")
pbx.append(f"\t\t\t\t\t\tTestTargetID = {target_id};")
pbx.append("\t\t\t\t\t};")
pbx.append("\t\t\t\t};")
pbx.append("\t\t\t};")
pbx.append(
    f"\t\t\tbuildConfigurationList = {proj_conf_list_id} /* Build configuration list for PBXProject \"{project_name}\" */;"
)
pbx.append("\t\t\tcompatibilityVersion = \"Xcode 14.0\";")
pbx.append("\t\t\tdevelopmentRegion = de;")
pbx.append("\t\t\thasScannedForEncodings = 0;")
pbx.append("\t\t\tknownRegions = (")
pbx.append("\t\t\t\tde,")
pbx.append("\t\t\t\ten,")
pbx.append("\t\t\t\tBase,")
pbx.append("\t\t\t);")
pbx.append(f"\t\t\tmainGroup = {main_group_id};")
pbx.append(f"\t\t\tproductRefGroup = {products_group_id} /* Products */;")
pbx.append("\t\t\tprojectDirPath = \"\";")
pbx.append("\t\t\tprojectRoot = \"\";")
pbx.append("\t\t\ttargets = (")
pbx.append(f"\t\t\t\t{target_id} /* {target_name} */,")
pbx.append(f"\t\t\t\t{test_target_id} /* {test_target_name} */,")
pbx.append("\t\t\t);")
pbx.append("\t\t};")
pbx.append("/* End PBXProject section */")

# PBXResourcesBuildPhase
pbx.append("\n/* Begin PBXResourcesBuildPhase section */")
pbx.append(f"\t\t{resources_build_phase_id} /* Resources */ = {{")
pbx.append("\t\t\tisa = PBXResourcesBuildPhase;")
pbx.append("\t\t\tbuildActionMask = 2147483647;")
pbx.append("\t\t\tfiles = (")
for item in file_entries:
    if item["is_resource"]:
        pbx.append(f"\t\t\t\t{item['build_id']} /* {item['filename']} in Resources */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\trunOnlyForDeploymentPostprocessing = 0;")
pbx.append("\t\t};")

pbx.append(f"\t\t{test_resources_build_phase_id} /* Resources */ = {{")
pbx.append("\t\t\tisa = PBXResourcesBuildPhase;")
pbx.append("\t\t\tbuildActionMask = 2147483647;")
pbx.append("\t\t\tfiles = (")
for item in test_resource_entries:
    if item["is_resource"]:
        pbx.append(f"\t\t\t\t{item['build_id']} /* {item['filename']} in Resources */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\trunOnlyForDeploymentPostprocessing = 0;")
pbx.append("\t\t};")
pbx.append("/* End PBXResourcesBuildPhase section */")

# PBXSourcesBuildPhase
pbx.append("\n/* Begin PBXSourcesBuildPhase section */")
pbx.append(f"\t\t{sources_build_phase_id} /* Sources */ = {{")
pbx.append("\t\t\tisa = PBXSourcesBuildPhase;")
pbx.append("\t\t\tbuildActionMask = 2147483647;")
pbx.append("\t\t\tfiles = (")
for item in file_entries:
    if item["is_source"]:
        pbx.append(f"\t\t\t\t{item['build_id']} /* {item['filename']} in Sources */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\trunOnlyForDeploymentPostprocessing = 0;")
pbx.append("\t\t};")

pbx.append(f"\t\t{test_sources_build_phase_id} /* Sources */ = {{")
pbx.append("\t\t\tisa = PBXSourcesBuildPhase;")
pbx.append("\t\t\tbuildActionMask = 2147483647;")
pbx.append("\t\t\tfiles = (")
for item in test_entries:
    if item["is_source"]:
        pbx.append(f"\t\t\t\t{item['build_id']} /* {item['filename']} in Sources */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\trunOnlyForDeploymentPostprocessing = 0;")
pbx.append("\t\t};")
pbx.append("/* End PBXSourcesBuildPhase section */")

# PBXTargetDependency
pbx.append("\n/* Begin PBXTargetDependency section */")
pbx.append(f"\t\t{test_dep_id} /* PBXTargetDependency */ = {{")
pbx.append("\t\t\tisa = PBXTargetDependency;")
pbx.append(f"\t\t\ttarget = {target_id} /* {target_name} */;")
pbx.append(f"\t\t\ttargetProxy = {test_container_proxy_id} /* PBXContainerItemProxy */;")
pbx.append("\t\t};")
pbx.append("/* End PBXTargetDependency section */")

# XCBuildConfiguration
pbx.append("\n/* Begin XCBuildConfiguration section */")
# Project Debug
pbx.append(f"\t\t{proj_conf_debug_id} /* Debug */ = {{")
pbx.append("\t\t\tisa = XCBuildConfiguration;")
pbx.append("\t\t\tbuildSettings = {")
pbx.append("\t\t\t\tALWAYS_SEARCH_USER_PATHS = NO;")
pbx.append("\t\t\t\tASSETCATALOG_COMPILER_GENERATE_SWIFT_ASSET_SYMBOL_EXTENSIONS = YES;")
pbx.append("\t\t\t\tCLANG_ANALYZER_NONNULL = YES;")
pbx.append("\t\t\t\tCLANG_ENABLE_MODULES = YES;")
pbx.append("\t\t\t\tDEBUG_INFORMATION_FORMAT = dwarf;")
pbx.append("\t\t\t\tENABLE_TESTABILITY = YES;")
pbx.append("\t\t\t\tENABLE_USER_SCRIPT_SANDBOXING = YES;")
pbx.append("\t\t\t\tGCC_DYNAMIC_NO_PIC = NO;")
pbx.append("\t\t\t\tGCC_OPTIMIZATION_LEVEL = 0;")
pbx.append("\t\t\t\tGCC_PREPROCESSOR_DEFINITIONS = (")
pbx.append("\t\t\t\t\t\"DEBUG=1\",")
pbx.append("\t\t\t\t\t\"$(inherited)\",")
pbx.append("\t\t\t\t);")
pbx.append("\t\t\t\tIPHONEOS_DEPLOYMENT_TARGET = 17.0;")
pbx.append("\t\t\t\tLOCALIZATION_PREFERS_STRING_CATALOGS = YES;")
pbx.append("\t\t\t\tMTL_ENABLE_DEBUG_INFO = INCLUDE_SOURCE;")
pbx.append("\t\t\t\tONLY_ACTIVE_ARCH = YES;")
pbx.append("\t\t\t\tSDKROOT = iphoneos;")
pbx.append("\t\t\t\tSTRING_CATALOG_GENERATE_SYMBOLS = YES;")
pbx.append("\t\t\t\tSWIFT_ACTIVE_COMPILATION_CONDITIONS = \"DEBUG $(inherited)\";")
pbx.append("\t\t\t\tSWIFT_OPTIMIZATION_LEVEL = \"-Onone\";")
pbx.append("\t\t\t};")
pbx.append("\t\t\tname = Debug;")
pbx.append("\t\t};")

# Project Release
pbx.append(f"\t\t{proj_conf_release_id} /* Release */ = {{")
pbx.append("\t\t\tisa = XCBuildConfiguration;")
pbx.append("\t\t\tbuildSettings = {")
pbx.append("\t\t\t\tALWAYS_SEARCH_USER_PATHS = NO;")
pbx.append("\t\t\t\tASSETCATALOG_COMPILER_GENERATE_SWIFT_ASSET_SYMBOL_EXTENSIONS = YES;")
pbx.append("\t\t\t\tCLANG_ANALYZER_NONNULL = YES;")
pbx.append("\t\t\t\tCLANG_ENABLE_MODULES = YES;")
pbx.append("\t\t\t\tDEBUG_INFORMATION_FORMAT = \"dwarf-with-dsym\";")
pbx.append("\t\t\t\tENABLE_NS_ASSERTIONS = NO;")
pbx.append("\t\t\t\tENABLE_USER_SCRIPT_SANDBOXING = YES;")
pbx.append("\t\t\t\tIPHONEOS_DEPLOYMENT_TARGET = 17.0;")
pbx.append("\t\t\t\tLOCALIZATION_PREFERS_STRING_CATALOGS = YES;")
pbx.append("\t\t\t\tMTL_ENABLE_DEBUG_INFO = NO;")
pbx.append("\t\t\t\tSDKROOT = iphoneos;")
pbx.append("\t\t\t\tSTRING_CATALOG_GENERATE_SYMBOLS = YES;")
pbx.append("\t\t\t\tSWIFT_COMPILATION_MODE = wholemodule;")
pbx.append("\t\t\t\tVALIDATE_PRODUCT = YES;")
pbx.append("\t\t\t};")
pbx.append("\t\t\tname = Release;")
pbx.append("\t\t};")

# App Target Debug & Release
for conf_id, conf_name in ((target_conf_debug_id, "Debug"), (target_conf_release_id, "Release")):
    pbx.append(f"\t\t{conf_id} /* {conf_name} */ = {{")
    pbx.append("\t\t\tisa = XCBuildConfiguration;")
    pbx.append("\t\t\tbuildSettings = {")
    pbx.append("\t\t\t\tASSETCATALOG_COMPILER_APPICON_NAME = AppIcon;")
    pbx.append("\t\t\t\tASSETCATALOG_COMPILER_GENERATE_ASSET_SYMBOLS = NO;")
    pbx.append("\t\t\t\tCLANG_ENABLE_MODULES = YES;")
    pbx.append("\t\t\t\tCODE_SIGN_STYLE = Automatic;")
    pbx.append(f"\t\t\t\tCURRENT_PROJECT_VERSION = {current_project_version};")
    pbx.append("\t\t\t\tDEVELOPMENT_TEAM = \"79T386JC4J\";")
    pbx.append("\t\t\t\tENABLE_PREVIEWS = YES;")
    pbx.append("\t\t\t\tGENERATE_INFOPLIST_FILE = NO;")
    pbx.append("\t\t\t\tINFOPLIST_FILE = Info.plist;")
    pbx.append("\t\t\t\tINSTALL_PATH = \"$(LOCAL_APPS_DIR)\";")
    pbx.append("\t\t\t\tSKIP_INSTALL = NO;")
    pbx.append("\t\t\t\tIPHONEOS_DEPLOYMENT_TARGET = 17.0;")
    pbx.append("\t\t\t\tLD_RUNPATH_SEARCH_PATHS = (")
    pbx.append("\t\t\t\t\t\"$(inherited)\",")
    pbx.append("\t\t\t\t\t\"@executable_path/Frameworks\",")
    pbx.append("\t\t\t\t);")
    pbx.append("\t\t\t\tLM_FILTER_WARNINGS = YES;")
    pbx.append(f"\t\t\t\tMARKETING_VERSION = {marketing_version};")
    pbx.append("\t\t\t\tPRODUCT_BUNDLE_IDENTIFIER = de.amon.trainSammler;")
    pbx.append("\t\t\t\tPRODUCT_NAME = \"$(TARGET_NAME)\";")
    pbx.append("\t\t\t\tSWIFT_EMIT_LOC_STRINGS = NO;")
    pbx.append("\t\t\t\tSWIFT_VERSION = 5.0;")
    pbx.append("\t\t\t\tTARGETED_DEVICE_FAMILY = \"1\";")
    pbx.append("\t\t\t};")
    pbx.append(f"\t\t\tname = {conf_name};")
    pbx.append("\t\t};")

# Test Target Debug & Release
for conf_id, conf_name in ((test_conf_debug_id, "Debug"), (test_conf_release_id, "Release")):
    pbx.append(f"\t\t{conf_id} /* {conf_name} */ = {{")
    pbx.append("\t\t\tisa = XCBuildConfiguration;")
    pbx.append("\t\t\tbuildSettings = {")
    pbx.append(f"\t\t\t\tBUNDLE_LOADER = \"$(TEST_HOST)\";")
    pbx.append("\t\t\t\tCODE_SIGN_STYLE = Automatic;")
    pbx.append(f"\t\t\t\tCURRENT_PROJECT_VERSION = {current_project_version};")
    pbx.append("\t\t\t\tDEVELOPMENT_TEAM = \"79T386JC4J\";")
    pbx.append("\t\t\t\tGENERATE_INFOPLIST_FILE = YES;")
    pbx.append("\t\t\t\tIPHONEOS_DEPLOYMENT_TARGET = 17.0;")
    pbx.append("\t\t\t\tLD_RUNPATH_SEARCH_PATHS = (")
    pbx.append("\t\t\t\t\t\"$(inherited)\",")
    pbx.append("\t\t\t\t\t\"@executable_path/Frameworks\",")
    pbx.append("\t\t\t\t\t\"@loader_path/Frameworks\",")
    pbx.append("\t\t\t\t);")
    pbx.append(f"\t\t\t\tMARKETING_VERSION = {marketing_version};")
    pbx.append("\t\t\t\tPRODUCT_BUNDLE_IDENTIFIER = de.amon.trainSammlerTests;")
    pbx.append("\t\t\t\tPRODUCT_NAME = \"$(TARGET_NAME)\";")
    pbx.append("\t\t\t\tSWIFT_EMIT_LOC_STRINGS = NO;")
    pbx.append("\t\t\t\tSWIFT_VERSION = 5.0;")
    pbx.append("\t\t\t\tTARGETED_DEVICE_FAMILY = \"1\";")
    pbx.append(f"\t\t\t\tTEST_HOST = \"$(BUILT_PRODUCTS_DIR)/{target_name}.app/$(BUNDLE_EXECUTABLE_FOLDER_PATH)/{target_name}\";")
    pbx.append("\t\t\t};")
    pbx.append(f"\t\t\tname = {conf_name};")
    pbx.append("\t\t};")
pbx.append("/* End XCBuildConfiguration section */")

# XCConfigurationList
pbx.append("\n/* Begin XCConfigurationList section */")
pbx.append(f"\t\t{proj_conf_list_id} /* Build configuration list for PBXProject \"{project_name}\" */ = {{")
pbx.append("\t\t\tisa = XCConfigurationList;")
pbx.append("\t\t\tbuildConfigurations = (")
pbx.append(f"\t\t\t\t{proj_conf_debug_id} /* Debug */,")
pbx.append(f"\t\t\t\t{proj_conf_release_id} /* Release */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\tdefaultConfigurationIsVisible = 0;")
pbx.append("\t\t\tdefaultConfigurationName = Release;")
pbx.append("\t\t};")

pbx.append(f"\t\t{target_conf_list_id} /* Build configuration list for PBXNativeTarget \"{target_name}\" */ = {{")
pbx.append("\t\t\tisa = XCConfigurationList;")
pbx.append("\t\t\tbuildConfigurations = (")
pbx.append(f"\t\t\t\t{target_conf_debug_id} /* Debug */,")
pbx.append(f"\t\t\t\t{target_conf_release_id} /* Release */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\tdefaultConfigurationIsVisible = 0;")
pbx.append("\t\t\tdefaultConfigurationName = Release;")
pbx.append("\t\t};")

pbx.append(f"\t\t{test_conf_list_id} /* Build configuration list for PBXNativeTarget \"{test_target_name}\" */ = {{")
pbx.append("\t\t\tisa = XCConfigurationList;")
pbx.append("\t\t\tbuildConfigurations = (")
pbx.append(f"\t\t\t\t{test_conf_debug_id} /* Debug */,")
pbx.append(f"\t\t\t\t{test_conf_release_id} /* Release */,")
pbx.append("\t\t\t);")
pbx.append("\t\t\tdefaultConfigurationIsVisible = 0;")
pbx.append("\t\t\tdefaultConfigurationName = Release;")
pbx.append("\t\t};")
pbx.append("/* End XCConfigurationList section */")

pbx.append("\t};")
pbx.append(f"\trootObject = {proj_id} /* Project object */;")
pbx.append("}")

content = "\n".join(pbx) + "\n"

os.makedirs("trainSammler.xcodeproj", exist_ok=True)
with open("trainSammler.xcodeproj/project.pbxproj", "w") as f:
    f.write(content)

scheme_dir = os.path.join("trainSammler.xcodeproj", "xcshareddata", "xcschemes")
os.makedirs(scheme_dir, exist_ok=True)
scheme_xml = f"""<?xml version="1.0" encoding="UTF-8"?>
<Scheme
   LastUpgradeVersion = "1600"
   version = "1.7">
   <BuildAction
      parallelizeBuildables = "YES"
      buildImplicitDependencies = "YES"
      buildArchitectures = "Automatic">
      <BuildActionEntries>
         <BuildActionEntry
            buildForTesting = "YES"
            buildForRunning = "YES"
            buildForProfiling = "YES"
            buildForArchiving = "YES"
            buildForAnalyzing = "YES">
            <BuildableReference
               BuildableIdentifier = "primary"
               BlueprintIdentifier = "{target_id}"
               BuildableName = "{target_name}.app"
               BlueprintName = "{target_name}"
               ReferencedContainer = "container:{project_name}.xcodeproj">
            </BuildableReference>
         </BuildActionEntry>
      </BuildActionEntries>
   </BuildAction>
   <TestAction
      buildConfiguration = "Debug"
      selectedDebuggerIdentifier = "Xcode.DebuggerFoundation.Debugger.LLDB"
      selectedLauncherIdentifier = "Xcode.DebuggerFoundation.Launcher.LLDB"
      shouldUseLaunchSchemeArgsEnv = "YES"
      shouldAutocreateTestPlan = "NO">
      <Testables>
         <TestableReference
            skipped = "NO"
            parallelizable = "NO">
            <BuildableReference
               BuildableIdentifier = "primary"
               BlueprintIdentifier = "{test_target_id}"
               BuildableName = "{test_target_name}.xctest"
               BlueprintName = "{test_target_name}"
               ReferencedContainer = "container:{project_name}.xcodeproj">
            </BuildableReference>
         </TestableReference>
      </Testables>
   </TestAction>
   <LaunchAction
      buildConfiguration = "Debug"
      selectedDebuggerIdentifier = "Xcode.DebuggerFoundation.Debugger.LLDB"
      selectedLauncherIdentifier = "Xcode.DebuggerFoundation.Launcher.LLDB"
      launchStyle = "0"
      useCustomWorkingDirectory = "NO"
      ignoresPersistentStateOnLaunch = "NO"
      debugDocumentVersioning = "YES"
      debugServiceExtension = "internal"
      allowLocationSimulation = "YES">
      <BuildableProductRunnable
         runnableDebuggingMode = "0">
         <BuildableReference
            BuildableIdentifier = "primary"
            BlueprintIdentifier = "{target_id}"
            BuildableName = "{target_name}.app"
            BlueprintName = "{target_name}"
            ReferencedContainer = "container:{project_name}.xcodeproj">
         </BuildableReference>
      </BuildableProductRunnable>
   </LaunchAction>
   <ProfileAction
      buildConfiguration = "Release"
      shouldUseLaunchSchemeArgsEnv = "YES"
      savedToolIdentifier = ""
      useCustomWorkingDirectory = "NO"
      debugDocumentVersioning = "YES">
      <BuildableProductRunnable
         runnableDebuggingMode = "0">
         <BuildableReference
            BuildableIdentifier = "primary"
            BlueprintIdentifier = "{target_id}"
            BuildableName = "{target_name}.app"
            BlueprintName = "{target_name}"
            ReferencedContainer = "container:{project_name}.xcodeproj">
         </BuildableReference>
      </BuildableProductRunnable>
   </ProfileAction>
   <AnalyzeAction
      buildConfiguration = "Debug">
   </AnalyzeAction>
   <ArchiveAction
      buildConfiguration = "Release"
      revealArchiveInOrganizer = "YES">
   </ArchiveAction>
</Scheme>
"""
with open(os.path.join(scheme_dir, "trainSammler.xcscheme"), "w") as f:
    f.write(scheme_xml)

print(f"Generated trainSammler.xcodeproj ({len(app_files)} app entries, {len(test_files)} test files, {len(test_resource_folders)} test resource folders) successfully!")
